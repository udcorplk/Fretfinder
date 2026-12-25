package com.fretfinder.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.method.LinkMovementMethod;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Add or edit a song: type, paste, upload a file (text, Word, PDF, photo) or scan with the camera.
 * Also receives text shared from a browser (Share → Save to UDCORP FretFinder).
 */
public class SongEditActivity extends Activity {
    public static final String EXTRA_ID = "id", EXTRA_TITLE = "title";
    /** Start straight into "upload" or "camera" (used by the Songs screen buttons). */
    public static final String EXTRA_START = "start";
    /** Pre-filled sheet (from Listen & write). */
    public static final String EXTRA_BODY = "body";
    /** Editor text size. The viewer measures with the same font and size so chords stay where you typed them. */
    public static final int EDITOR_SP = 14;

    private static final int REQ_CAMERA = 11, REQ_FILE = 12;
    private static final String PREF_KEY = "vision_key";

    private SongLibrary lib;
    private SharedPreferences prefs;
    private EditText title, artist, body;
    private String editId;
    private Dialog progress;
    private final Handler main = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Ui.themeWindow(this);
        lib = new SongLibrary(this);
        prefs = getSharedPreferences("ocr", MODE_PRIVATE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Ui.background());
        root.setPadding(px(16), px(12), px(16), px(12));

        // header
        LinearLayout header = row();
        TextView cancel = Ui.pill(this, "Cancel");
        ((LinearLayout.LayoutParams) cancel.getLayoutParams()).setMargins(0, 0, px(12), 0);
        cancel.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { finish(); } });
        header.addView(cancel);
        TextView heading = Ui.label(this, "Add song", 24, Ui.TEXT, Ui.DISPLAY);
        header.addView(heading, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView save = Ui.primary(this, "Save");
        save.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { save(); } });
        header.addView(save);
        root.addView(header);

        // Sinhala letters bar: always in view when the words are in English letters; becomes Undo after converting
        siBar = new LinearLayout(this);
        siBar.setGravity(Gravity.CENTER_VERTICAL);
        siBar.setPadding(px(14), px(10), px(10), px(10));
        siBar.setBackground(Ui.rounded(this, 0x26AD95EE, 16, 0x66AD95EE));
        siText = Ui.label(this, "", 13, Ui.TEXT, Ui.BODY_BOLD);
        siText.setLineSpacing(0, 1.1f);
        siBar.addView(siText, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        toSiBtn = Ui.pill(this, "");
        toSiBtn.setSingleLine(true);
        ((LinearLayout.LayoutParams) toSiBtn.getLayoutParams()).setMargins(px(10), 0, 0, 0);
        toSiBtn.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { convertToSinhala(); } });
        siBar.addView(toSiBtn);
        LinearLayout.LayoutParams sbl = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sbl.setMargins(0, px(10), 0, 0);
        root.addView(siBar, sbl);
        siBar.setVisibility(View.GONE);

        // import row: Paste · Upload · Camera
        HorizontalScrollView ihs = new HorizontalScrollView(this);
        ihs.setHorizontalScrollBarEnabled(false);
        LinearLayout imports = row();
        imports.setPadding(0, px(10), 0, 0);
        TextView paste = Ui.pill(this, "Paste");
        ((LinearLayout.LayoutParams) paste.getLayoutParams()).setMargins(0, 0, 0, 0);
        paste.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { paste(); } });
        imports.addView(paste);
        TextView upload = Ui.pill(this, "↑  Upload file");
        upload.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { pickFile(); } });
        imports.addView(upload);
        TextView camera = Ui.pill(this, "◉  Scan with camera");
        camera.setBackground(Ui.gradient(this, Ui.TEAL, 21));
        camera.setTextColor(Ui.ON_ACCENT);
        camera.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { takePhoto(); } });
        camera.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) { askForKey(null); return true; }
        });
        imports.addView(camera);
        ihs.addView(imports);
        root.addView(ihs);

        title = field("Song title  ·  ගීතයේ නම", false);
        artist = field("Artist (optional)", false);
        root.addView(title, fieldLp(50));
        root.addView(artist, fieldLp(50));

        // section quick-insert: [Intro] [Verse n] [Chorus] [Bridge] [Outro]
        HorizontalScrollView shs = new HorizontalScrollView(this);
        shs.setHorizontalScrollBarEnabled(false);
        LinearLayout sections = row();
        sections.setPadding(0, px(10), 0, 0);
        sections.addView(Ui.label(this, "Add section", 12, Ui.TEXT_DIM, Ui.BODY_BOLD));
        for (final String s : new String[]{"Intro", "Verse", "Chorus", "Bridge", "Outro"}) {
            TextView b = Ui.label(this, "[" + (s.equals("Verse") ? "Verse +" : s) + "]", 12, Ui.ROSE[0], Ui.BODY_BOLD);
            b.setGravity(Gravity.CENTER);
            b.setPadding(px(12), 0, px(12), 0);
            b.setBackground(Ui.rounded(this, 0x26EA86AD, 15, 0x55EA86AD));
            Ui.pressEffect(b);
            b.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { insertSection(s); } });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, px(30));
            lp.setMargins(px(6), 0, 0, 0);
            sections.addView(b, lp);
        }
        shs.addView(sections);
        root.addView(shs);

        body = field("Paste, upload or scan chords, lyrics or tabs here.\n\n[Verse 1]\nG          D\nලස්සන ගීතයක්\n\nTab lines work too:\ne|---0---3---|", true);
        body.setTypeface(Typeface.MONOSPACE);
        body.setTextSize(EDITOR_SP);
        body.setGravity(Gravity.TOP | Gravity.START);
        body.setHorizontallyScrolling(true);
        body.setPadding(px(16), px(14), px(16), px(14));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        blp.setMargins(0, px(10), 0, 0);
        root.addView(body, blp);
        body.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence c, int a, int b2, int d) {}
            @Override public void onTextChanged(CharSequence c, int a, int b2, int d) {}
            @Override public void afterTextChanged(android.text.Editable e) { refreshSiBar(); }
        });
        body.post(new Runnable() {
            @Override public void run() {
                styleSiButton();
                if (getIntent().getBooleanExtra(EXTRA_SINHALA, false) && SinhalaScript.hasLatin(lyricsOnly(body.getText().toString())))
                    convertToSinhala();
            }
        });
        TextView tip = Ui.label(this, "Tip: put each chord directly above the letter where it changes, using spaces. "
                + "The song screen places chords exactly where you see them here.", 12, Ui.TEXT_DIM, null);
        tip.setPadding(px(4), px(8), px(4), 0);
        root.addView(tip);

        // edit existing / prefill / shared text
        Intent in = getIntent();
        editId = in.getStringExtra(EXTRA_ID);
        if (editId != null) {
            SongLibrary.Song s = lib.find(editId);
            if (s != null) { title.setText(s.title); artist.setText(s.artist); body.setText(s.body); }
            heading.setText(Lang.t("Edit song"));
        } else if (Intent.ACTION_VIEW.equals(in.getAction()) && in.getData() != null) {
            if (openShared(in.getData())) return;
        } else if (Intent.ACTION_SEND.equals(in.getAction())) {
            String shared = in.getStringExtra(Intent.EXTRA_TEXT);
            String subject = in.getStringExtra(Intent.EXTRA_SUBJECT);
            Uri stream = in.getParcelableExtra(Intent.EXTRA_STREAM);
            // a FretFinder song or setlist file: add it straight to the library
            if (stream != null && looksJson(stream, in.getType()) && openShared(stream)) return;
            String[] fromFriend = SongShare.parseText(shared);     // text shared from FretFinder (or a scanned QR code)
            if (fromFriend != null) {
                title.setText(fromFriend[0]);
                artist.setText(fromFriend[1]);
                body.setText(fromFriend[2]);
                heading.setText(Lang.t("Check and save"));
            } else {
                if (shared != null) body.setText(shared);
                if (subject != null) title.setText(cleanTitle(subject));
            }
            if (shared == null && stream != null) importUri(stream);
        } else if (in.getStringExtra(EXTRA_TITLE) != null) {
            title.setText(in.getStringExtra(EXTRA_TITLE));
        }
        if (editId == null && in.getStringExtra(EXTRA_BODY) != null) {
            body.setText(in.getStringExtra(EXTRA_BODY));
            heading.setText(Lang.t("Check and save"));
            Toast.makeText(this, Lang.t("Fix any words or chords, add a title, then Save to keep it in your library."), Toast.LENGTH_LONG).show();
        }

        setContentView(root);

        if (state == null) {
            String start = in.getStringExtra(EXTRA_START);
            if ("camera".equals(start)) takePhoto();
            else if ("upload".equals(start)) pickFile();
        }
    }

    /** "Song Name Chords by Artist | Site" → "Song Name" */
    static String cleanTitle(String s) {
        return s.replaceAll("(?i)\\s*(chords|tabs?|guitar|lyrics)\\b.*$", "").replaceAll("\\s*[|–-].*$", "").trim();
    }

    // ── Sections ─────────────────────────────────────────────────────────

    private void insertSection(String name) {
        String text = body.getText().toString();
        String label = name;
        if (name.equals("Verse")) {
            int max = 0;
            Matcher m = Pattern.compile("(?im)^\\s*\\[?verse\\s*(\\d+)").matcher(text);
            while (m.find()) max = Math.max(max, Integer.parseInt(m.group(1)));
            label = "Verse " + (max + 1);
        }
        int pos = Math.max(0, body.getSelectionStart());
        int lineStart = text.lastIndexOf('\n', pos - 1) + 1;
        boolean atLineStart = text.substring(lineStart, pos).trim().isEmpty();
        StringBuilder ins = new StringBuilder();
        if (!atLineStart) ins.append('\n');
        if (lineStart > 1 && !text.substring(0, lineStart).endsWith("\n\n")) ins.append('\n');
        ins.append('[').append(label).append("]\n");
        int at = atLineStart ? lineStart : pos;
        body.getText().replace(at, pos, ins.toString());
        body.setSelection(at + ins.length());
        body.requestFocus();
    }

    // ── Paste / upload / camera ──────────────────────────────────────────

    private void paste() {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        ClipData clip = cm == null ? null : cm.getPrimaryClip();
        if (clip == null || clip.getItemCount() == 0) {
            Toast.makeText(this, "Clipboard is empty. Copy the chords first.", Toast.LENGTH_SHORT).show();
            return;
        }
        CharSequence t = clip.getItemAt(0).coerceToText(this);
        body.getText().insert(Math.max(0, body.getSelectionStart()), t);
    }

    private void pickFile() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                "text/*", "application/pdf", "image/*",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "application/octet-stream"});
        try {
            startActivityForResult(i, REQ_FILE);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "No file picker found on this phone", Toast.LENGTH_SHORT).show();
        }
    }

    private void takePhoto() {
        if (key().isEmpty() && !Cloud.ready(this)) {
            prepare(new Runnable() { @Override public void run() { takePhoto(); } });
            return;
        }
        CaptureProvider.file(this).delete();
        Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        i.putExtra(MediaStore.EXTRA_OUTPUT, CaptureProvider.uri());
        i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.setClipData(ClipData.newRawUri("scan", CaptureProvider.uri()));
        try {
            startActivityForResult(i, REQ_CAMERA);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "No camera app found on this phone", Toast.LENGTH_SHORT).show();
        } catch (SecurityException e) {
            Toast.makeText(this, "The camera app wouldn't open from here. Take the photo in your camera app, then use Upload file.", Toast.LENGTH_LONG).show();
            pickFile();
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK) return;
        if (req == REQ_CAMERA) {
            if (CaptureProvider.file(this).length() == 0) {
                Toast.makeText(this, "The camera didn't save a photo. Try again.", Toast.LENGTH_SHORT).show();
                return;
            }
            recognize(null, CaptureProvider.uri());
        } else if (req == REQ_FILE && data != null && data.getData() != null) {
            importUri(data.getData());
        }
    }

    private void importUri(final Uri uri) {
        final Importer.Kind kind = Importer.kind(this, uri);
        final String name = Importer.displayName(this, uri);
        if (title.getText().toString().trim().isEmpty() && !name.isEmpty()) title.setText(Importer.titleFromName(name));
        try {
            switch (kind) {
                case TEXT:
                case UNKNOWN:
                    insertImported(Importer.readText(this, uri));
                    break;
                case DOCX:
                    ChordBook.Result book = ChordBook.split(Importer.readDocxParagraphs(this, uri));
                    if (book.songs.size() >= 2) bookDialog(book, name);
                    else insertImported(Importer.readDocx(this, uri));
                    break;
                case PDF:
                case IMAGE:
                    if (key().isEmpty() && !Cloud.ready(this)) {
                        prepare(new Runnable() { @Override public void run() { importUri(uri); } });
                        return;
                    }
                    recognize(kind == Importer.Kind.PDF ? uri : null, kind == Importer.Kind.IMAGE ? uri : null);
                    break;
            }
        } catch (Exception e) {
            Toast.makeText(this, "Couldn't read " + (name.isEmpty() ? "that file" : name) + ": " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    /** A Word file with many songs: import them all as separate songs (optionally a setlist per artist). */
    private void bookDialog(final ChordBook.Result book, final String fileName) {
        int a = book.artists();
        String msg = Lang.sinhala()
                ? "මෙම ගොනුවේ කෝඩ් සහිත ගීත " + book.songs.size() + " ක් ඇත" + (a > 0 ? " (ගායකයන් " + a + ")" : "") + "."
                : "This file has " + book.songs.size() + " songs with chords" + (a > 0 ? " by " + a + " artists" : "") + ".";
        if (book.withoutChords > 0) msg += Lang.sinhala() ? "\nකෝඩ් නොමැති ශීර්ෂ " + book.withoutChords + " ක් මඟ හරිනු ලැබේ."
                : "\n" + book.withoutChords + " titles without chords will be skipped.";
        msg += Lang.sinhala() ? "\n\nසියල්ල වෙනම ගීත ලෙස ඔබේ පුස්තකාලයට එක් කරන්නද?" : "\n\nAdd them all to your library as separate songs? Songs you already have are skipped.";
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(Lang.t("Import chord book"))
                .setMessage(msg)
                .setPositiveButton(Lang.t("Import all"), new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { importBook(book, false); }
                })
                .setNeutralButton(a > 1 ? Lang.t("Import + setlist per artist") : Lang.t("Cancel"), new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { if (book.artists() > 1) importBook(book, true); }
                })
                .setNegativeButton(Lang.t("Open as one song"), new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        StringBuilder sb = new StringBuilder();
                        for (ChordBook.BookSong s : book.songs) sb.append('[').append(s.title).append("]\n").append(s.body).append('\n');
                        insertImported(sb.toString());
                    }
                })
                .show();
    }

    private void importBook(ChordBook.Result book, boolean setlists) {
        List<SongLibrary.Song> songs = new java.util.ArrayList<SongLibrary.Song>();
        for (ChordBook.BookSong b : book.songs) songs.add(new SongLibrary.Song("", b.title, b.artist, b.body, false));
        int[] added = new int[1];
        List<String> ids = lib.addAll(songs, added);
        int sets = 0;
        if (setlists) {
            java.util.LinkedHashMap<String, List<String>> byArtist = new java.util.LinkedHashMap<String, List<String>>();
            for (int i = 0; i < book.songs.size(); i++) {
                String a = book.songs.get(i).artist.isEmpty() ? Lang.t("Other songs") : book.songs.get(i).artist;
                if (!byArtist.containsKey(a)) byArtist.put(a, new java.util.ArrayList<String>());
                if (!byArtist.get(a).contains(ids.get(i))) byArtist.get(a).add(ids.get(i));
            }
            java.util.Set<String> existing = new java.util.HashSet<String>();
            for (SongLibrary.Setlist s : lib.setlists()) existing.add(s.name);
            for (java.util.Map.Entry<String, List<String>> e : byArtist.entrySet()) {
                if (existing.contains(e.getKey())) continue;
                SongLibrary.Setlist s = lib.newSetlist(e.getKey());
                s.songIds.addAll(e.getValue());
                lib.saveSetlist(s);
                sets++;
            }
        }
        int skipped = book.songs.size() - added[0];
        String m = Lang.sinhala()
                ? "ගීත " + added[0] + " ක් එක් කළා" + (skipped > 0 ? " (දැනටමත් තිබූ " + skipped + " ක් මඟ හැරියා)" : "") + (sets > 0 ? ", ලැයිස්තු " + sets + " ක්" : "")
                : "Added " + added[0] + " songs" + (skipped > 0 ? " (" + skipped + " already in your library)" : "") + (sets > 0 ? " and " + sets + " artist setlists" : "");
        Toast.makeText(this, m, Toast.LENGTH_LONG).show();
        finish();
    }

    private TextView toSiBtn, siText;
    private LinearLayout siBar;
    private String beforeSi, afterSi;   // set while a Sinhala conversion can be undone
    public static final String EXTRA_SINHALA = "sinhala";

    private void styleSiButton() {
        boolean undo = beforeSi != null;
        toSiBtn.setText(undo ? "↶  " + Lang.t("Undo") : "අ  " + Lang.t("Convert"));
        toSiBtn.setBackground(Ui.gradient(this, undo ? Ui.AMBER : Ui.VIOLET, 21));
        toSiBtn.setTextColor(Ui.ON_ACCENT);
        siText.setText(undo
                ? Lang.t("Now in Sinhala letters. Fix any word, then Save. FretFinder remembers your fixes.")
                : Lang.t("The words are in English letters. Convert them to Sinhala letters?"));
        refreshSiBar();
    }

    private void refreshSiBar() {
        if (siBar == null || body == null) return;
        boolean show = beforeSi != null || SinhalaScript.hasLatin(lyricsOnly(body.getText().toString()));
        siBar.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    /** The text without chord lines, section labels or info lines, to see whether there are Singlish words. */
    private static String lyricsOnly(String text) {
        StringBuilder b = new StringBuilder();
        for (String l : text.split("\n")) {
            String t = l.trim();
            if (t.isEmpty() || t.startsWith("[") || ChordUtils.isChordLine(l) || t.matches("(?i).*\\b(key|time|capo|tempo)\\s*:.*")) continue;
            b.append(l.replaceAll("\\[[^\\]]*\\]", "")).append('\n');
        }
        return b.toString();
    }

    /** Rewrites the words in Sinhala letters, keeping each chord over the same syllable. The button then becomes Undo. */
    private void convertToSinhala() {
        if (beforeSi != null) { undoSinhala(); return; }
        String before = body.getText().toString();
        if (!SinhalaScript.hasLatin(lyricsOnly(before))) { Toast.makeText(this, Lang.t("No Singlish words to convert"), Toast.LENGTH_SHORT).show(); return; }
        String after = SinhalaScript.convertSheet(before, editorMeasurer());
        if (after.equals(before)) { Toast.makeText(this, Lang.t("No Singlish words to convert"), Toast.LENGTH_SHORT).show(); return; }
        beforeSi = before;
        afterSi = after;
        body.setText(after);
        styleSiButton();
    }

    private void undoSinhala() {
        final Runnable restore = new Runnable() {
            @Override public void run() {
                body.setText(beforeSi);
                beforeSi = null;
                afterSi = null;
                styleSiButton();
            }
        };
        if (body.getText().toString().equals(afterSi)) { restore.run(); return; }
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(Lang.t("Undo Sinhala letters?"))
                .setMessage(Lang.t("This goes back to the English letters. Changes you made after converting will be lost."))
                .setPositiveButton(Lang.t("Undo"), new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { restore.run(); }
                })
                .setNegativeButton(Lang.t("Cancel"), null)
                .show();
    }

    private void insertImported(String text) {
        if (text == null || text.trim().isEmpty()) {
            Toast.makeText(this, "No text found", Toast.LENGTH_SHORT).show();
            return;
        }
        if (body.getText().toString().trim().isEmpty()) body.setText(text);
        else body.getText().insert(Math.max(0, body.getSelectionStart()), "\n" + text);
        body.setSelection(0);
    }

    /** Reads text from a photo (imageUri) or every page of a PDF (pdfUri) on a background thread. */
    private void recognize(final Uri pdfUri, final Uri imageUri) {
        showProgress(pdfUri != null ? "Reading the PDF…" : "Reading the photo…");
        final SongParser.Measurer ms = editorMeasurer();
        final String apiKey = key();
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    StringBuilder out = new StringBuilder();
                    if (pdfUri != null) {
                        List<Bitmap> pages = Importer.renderPdf(SongEditActivity.this, pdfUri, 8);
                        for (int i = 0; i < pages.size(); i++) {
                            final int n = i + 1, total = pages.size();
                            main.post(new Runnable() { @Override public void run() { setProgressText("Reading page " + n + " of " + total + "…"); } });
                            String t = OcrLayout.rebuild(VisionOcr.read(SongEditActivity.this, pages.get(i), apiKey, total - i), ms);
                            pages.get(i).recycle();
                            if (out.length() > 0) out.append('\n');
                            out.append(t);
                        }
                    } else {
                        Bitmap bmp = Importer.loadImage(SongEditActivity.this, imageUri, 2000);
                        out.append(OcrLayout.rebuild(VisionOcr.read(SongEditActivity.this, bmp, apiKey, 1), ms));
                        bmp.recycle();
                    }
                    final String text = out.toString();
                    main.post(new Runnable() {
                        @Override public void run() {
                            hideProgress();
                            insertImported(text);
                            if (!text.trim().isEmpty())
                                Toast.makeText(SongEditActivity.this, "Done. Check the chords and words, then Save.", Toast.LENGTH_LONG).show();
                        }
                    });
                } catch (final Exception e) {
                    main.post(new Runnable() {
                        @Override public void run() {
                            hideProgress();
                            showScanError(e);
                        }
                    });
                }
            }
        }).start();
    }

    /** Explains a failed scan in plain words, with Google's exact message underneath. */
    private void showScanError(Exception e) {
        if (e instanceof Cloud.Refused) {                       // FretFinder's server said why, in plain words
            new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle(Lang.t("Couldn't scan"))
                    .setMessage(Lang.t(e.getMessage()))
                    .setPositiveButton(Lang.t("OK"), null)
                    .setNeutralButton(Lang.t("Use my own key"), new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int w) { askForKey(null); }
                    })
                    .show();
            return;
        }
        String raw = String.valueOf(e.getMessage());
        String m = raw.toLowerCase();
        int status = e instanceof VisionOcr.OcrException ? ((VisionOcr.OcrException) e).status : 0;
        String title, fix;
        boolean keyProblem = false;
        if (m.contains("billing")) {
            title = "Billing isn't turned on";
            fix = "Google needs a billing account linked to this Cloud project before Vision works (the free allowance still applies). "
                    + "In Google Cloud: ☰ → Billing → Link a billing account to your FretFinder project. Then wait a few minutes and scan again.";
        } else if (m.contains("has not been used") || m.contains("is disabled") || m.contains("service_disabled") || m.contains("not enabled")) {
            title = "Cloud Vision API is off";
            fix = "In Google Cloud, select your FretFinder project, search “Cloud Vision API” and tap Enable. "
                    + "If you just enabled it, wait 2–5 minutes and try again.";
        } else if (m.contains("blocked") || m.contains("android client") || m.contains("referer") || m.contains("are not allowed")) {
            title = "The key's app restriction doesn't match";
            fix = "Open the key in Google Cloud → Application restrictions → Android apps and check:\n"
                    + "Package name: com.fretfinder.app\nSHA-1: B7:B4:FA:63:0E:7A:05:A7:FF:A1:21:BB:80:C7:32:C5:B2:08:D3:05\n"
                    + "Also make sure this is the latest FretFinder APK. Changes can take 5 minutes.";
        } else if (m.contains("api key not valid") || m.contains("api_key_invalid") || m.contains("invalid api key")) {
            title = "The key isn't valid";
            fix = "Copy the key again from Google Cloud (Credentials → Show key → copy) and paste the whole key.";
            keyProblem = true;
        } else if (m.contains("api restriction") || m.contains("method") && m.contains("blocked")) {
            title = "The key isn't allowed to use Vision";
            fix = "Open the key in Google Cloud → API restrictions → make sure Cloud Vision API is ticked, then Save.";
        } else if (e instanceof java.io.IOException && status == 0) {
            title = m.contains("eacces") || m.contains("permission") ? "The photo couldn't be opened" : "No internet connection";
            fix = title.startsWith("No") ? "Scanning needs internet. Connect and try again."
                    : "Try again, or take the photo with your camera app and use Upload file → choose the photo.";
        } else if (status == 403 || m.contains("permission")) {
            title = "Google denied the request";
            fix = "Usually one of these, in your FretFinder Cloud project:\n• Cloud Vision API isn't enabled\n• Billing isn't linked\n"
                    + "• The key's restrictions don't match (package com.fretfinder.app and the SHA-1)\nFix it, wait a few minutes, then scan again.";
        } else {
            title = "Couldn't read it";
            fix = "Try again with a sharper, well-lit photo of the whole page.";
        }
        final boolean askKey = keyProblem;
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(title)
                .setMessage(fix + "\n\nGoogle's message" + (status > 0 ? " (" + status + ")" : "") + ":\n" + raw)
                .setPositiveButton("OK", null)
                .setNeutralButton(askKey ? "Change key" : "Open Google Cloud", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        if (askKey) { askForKey(null); return; }
                        try {
                            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://console.cloud.google.com/apis/library/vision.googleapis.com")));
                        } catch (Exception ignored) {}
                    }
                })
                .show();
    }

    private SongParser.Measurer editorMeasurer() {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(Typeface.MONOSPACE);
        p.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, EDITOR_SP, getResources().getDisplayMetrics()));
        return new SongParser.Measurer() { @Override public float width(String s) { return p.measureText(s); } };
    }

    // ── Text recognition key ─────────────────────────────────────────────

    /** Before the first scan: say where the photo goes (FretFinder's server), or ask for a key when there is no server. */
    private void prepare(Runnable then) {
        if (Cloud.on()) Cloud.ask(this, then, null);
        else askForKey(then);
    }

    private String key() { return prefs.getString(PREF_KEY, "").trim(); }

    /** Asks for a Google Cloud Vision API key (stored only on this phone). Long-press "Scan" to change it. */
    private void askForKey(final Runnable then) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(px(22), px(8), px(22), 0);
        TextView info = Ui.label(this,
                "Reading photos and PDFs uses Google Cloud Vision, which reads Sinhala and English. "
                        + "Paste your API key once; it's kept only on this phone. Photos are sent to Google to read the text.\n\n"
                        + "Get a key: console.cloud.google.com → enable “Cloud Vision API” → Credentials → Create API key. "
                        + "Google gives a free monthly allowance; check Google's Vision pricing page for current limits.\n\n"
                        + "No key? Use your phone's “copy text from image” (Google Lens), then tap Paste.", 13, Ui.TEXT_SOFT, null);
        info.setLineSpacing(0, 1.15f);
        box.addView(info);
        final EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setHint("Paste API key (starts with AIza…)");
        field.setHintTextColor(Ui.TEXT_FAINT);
        field.setTextColor(Ui.TEXT);
        field.setText(key());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, px(12), 0, 0);
        box.addView(field, lp);
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Scan setup")
                .setView(box)
                .setNegativeButton("Cancel", null)
                .setNeutralButton("Open Google Cloud", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        try {
                            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://console.cloud.google.com/apis/library/vision.googleapis.com")));
                        } catch (Exception ignored) {}
                    }
                })
                .setPositiveButton("Save key", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        String k = field.getText().toString().trim();
                        prefs.edit().putString(PREF_KEY, k).apply();
                        if (!k.isEmpty() && then != null) then.run();
                    }
                })
                .show();
    }

    // ── Progress ─────────────────────────────────────────────────────────

    private TextView progressText;

    private void showProgress(String msg) {
        progress = new Dialog(this);
        progress.requestWindowFeature(Window.FEATURE_NO_TITLE);
        progress.setCancelable(false);
        LinearLayout box = row();
        box.setPadding(px(22), px(18), px(26), px(18));
        box.setBackground(Ui.hero(this, 22));
        ProgressBar bar = new ProgressBar(this);
        bar.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(Ui.TEAL[0]));
        box.addView(bar, new LinearLayout.LayoutParams(px(36), px(36)));
        progressText = Ui.label(this, msg, 15, Ui.HERO_INK, Ui.BODY_BOLD);
        progressText.setPadding(px(16), 0, 0, 0);
        box.addView(progressText, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        progress.setContentView(box);
        if (progress.getWindow() != null) progress.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        progress.show();
        if (progress.getWindow() != null) {
            int w = Math.min(getResources().getDisplayMetrics().widthPixels - px(48), px(380));
            progress.getWindow().setLayout(w, android.view.WindowManager.LayoutParams.WRAP_CONTENT);
        }
    }

    private void setProgressText(String s) { if (progressText != null) progressText.setText(s); }

    private void hideProgress() {
        if (progress != null && progress.isShowing()) progress.dismiss();
        progress = null;
    }

    // ── Save ─────────────────────────────────────────────────────────────

    private void save() {
        String t = title.getText().toString().trim();
        String b = body.getText().toString();
        if (t.isEmpty()) { title.setError("Enter a title"); return; }
        if (b.trim().isEmpty()) { Toast.makeText(this, "Add the chords or lyrics first", Toast.LENGTH_SHORT).show(); return; }
        if (beforeSi != null) {   // remember the words the person corrected, for every song from now on
            java.util.List<String[]> fixes = SinhalaScript.corrections(beforeSi, afterSi, b);
            if (!fixes.isEmpty()) {
                SettingsSheet.learnWords(this, fixes);
                Toast.makeText(this, Lang.t("Saved. Your word fixes will be used in other songs too."), Toast.LENGTH_SHORT).show();
            }
        }
        String id = lib.save(editId, t, artist.getText().toString().trim(), b);
        AutoBackup.run(this, true);
        if (editId == null) {
            Intent i = new Intent(this, SongViewActivity.class);
            i.putExtra(SongViewActivity.EXTRA_ID, id);
            startActivity(i);
        }
        finish();
    }

    // ── helpers ──────────────────────────────────────────────────────────

    private EditText field(String hint, boolean multi) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setHintTextColor(Ui.TEXT_FAINT);
        e.setTextColor(Ui.TEXT);
        e.setTextSize(16);
        e.setTypeface(Ui.BODY);
        e.setSingleLine(!multi);
        e.setBackground(Ui.rounded(this, Ui.CARD, 14, Ui.BORDER));
        e.setPadding(px(16), 0, px(16), 0);
        return e;
    }

    private LinearLayout.LayoutParams fieldLp(int h) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(h));
        lp.setMargins(0, px(10), 0, 0);
        return lp;
    }

    private LinearLayout row() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    private int px(float dp) { return Ui.px(this, dp); }

    @Override
    protected void onDestroy() {
        hideProgress();
        super.onDestroy();
    }

    private boolean looksJson(Uri u, String type) {
        String n = Importer.displayName(this, u).toLowerCase(java.util.Locale.ROOT);
        return n.endsWith(".json") || "application/json".equals(type) || "application/octet-stream".equals(type) && n.endsWith(".json");
    }

    /**
     * Opens a shared song/setlist file (or a FretFinder backup) and adds it to the library.
     * Returns true when it handled the file (this screen then closes).
     */
    private boolean openShared(Uri uri) {
        final String text;
        try { text = Importer.readText(this, uri); } catch (Exception e) { return false; }
        final SongShare.Data d = SongShare.parse(text);
        if (d == null) {
            try {                                           // a full backup file
                BackupMerge.Data b = Backup.parse(text);
                BackupMerge.Result r = Backup.apply(this, b, false);
                Toast.makeText(this, Lang.t("Added") + " " + r.addedSongs + " " + Lang.t(r.addedSongs == 1 ? "song" : "songs")
                        + ", " + r.addedSets + " " + Lang.t(r.addedSets == 1 ? "setlist" : "setlists"), Toast.LENGTH_LONG).show();
                startActivity(new Intent(this, SongsActivity.class));
                finish();
                return true;
            } catch (Exception notBackup) { return false; }
        }
        if (d.songs.isEmpty()) return false;
        int[] added = new int[1];
        List<String> ids = lib.addAll(d.songs, added);
        for (java.util.Map.Entry<Integer, int[]> st : d.settings.entrySet())
            if (st.getKey() < ids.size() && SongSettings.get(this, ids.get(st.getKey())) == null) SongSettings.put(this, ids.get(st.getKey()), st.getValue());
        AutoBackup.run(this, true);
        if ("setlist".equals(d.kind)) {
            SongLibrary.Setlist set = lib.newSetlist(d.name.isEmpty() ? Lang.t("Shared setlist") : d.name);
            set.songIds.clear();
            set.songIds.addAll(ids);
            lib.saveSetlist(set);
            Toast.makeText(this, "“" + set.name + "”: " + ids.size() + " " + Lang.t("songs") + " (" + added[0] + " " + Lang.t("new") + ")", Toast.LENGTH_LONG).show();
            Intent i = new Intent(this, SetlistsActivity.class);
            i.putExtra(SetlistsActivity.EXTRA_ID, set.id);
            startActivity(i);
        } else {
            Toast.makeText(this, added[0] > 0 ? Lang.t("Song added to your library") : Lang.t("You already have this song"), Toast.LENGTH_SHORT).show();
            Intent i = new Intent(this, SongViewActivity.class);
            i.putExtra(SongViewActivity.EXTRA_ID, ids.get(0));
            startActivity(i);
        }
        finish();
        return true;
    }
}
