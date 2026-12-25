package com.fretfinder.app;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Splits a Word "chord book" into separate songs:
 * song titles are the headings at one level (usually Heading 2), the heading above them
 * (usually Heading 1) is the artist or group, and everything under a title is the song.
 * Only songs that contain chords are kept. Pure Java (testable off-device).
 */
public final class ChordBook {
    private ChordBook() {}

    public static final class Para {
        public final String style, text;
        public Para(String style, String text) { this.style = style == null ? "" : style; this.text = text == null ? "" : text; }
    }

    public static final class BookSong {
        public final String title, artist, body;
        BookSong(String t, String a, String b) { title = t; artist = a; body = b; }
    }

    public static final class Result {
        public final List<BookSong> songs = new ArrayList<BookSong>();
        public int withoutChords = 0;
        public int artists() {
            java.util.Set<String> s = new java.util.HashSet<String>();
            for (BookSong b : songs) if (!b.artist.isEmpty()) s.add(b.artist);
            return s.size();
        }
    }

    /** 1 or 2 for "Heading1"/"Heading 1"/"Title"…, 3 for Heading 3, 0 for body text. */
    static int level(String style) {
        String s = style.toLowerCase(Locale.ROOT).replace(" ", "");
        if (s.equals("title")) return 1;
        if (s.startsWith("heading") && s.length() > 7 && Character.isDigit(s.charAt(7))) return s.charAt(7) - '0';
        return 0;
    }

    static String cleanTitle(String t) {
        return t.trim().replaceFirst("^\\d{1,4}\\s*[.)\\-:]\\s*", "").trim();
    }

    private static boolean isIndexHeading(String t) {
        return t.trim().toLowerCase(Locale.ROOT).matches("(song )?(index|contents|table of contents|songs)");
    }

    public static Result split(List<Para> paras) {
        int h1 = 0, h2 = 0;
        for (Para p : paras) { int l = level(p.style); if (l == 1) h1++; else if (l == 2) h2++; }
        int songLevel = h2 >= 2 ? 2 : h1 >= 2 ? 1 : 0;
        Result r = new Result();
        if (songLevel == 0) return r;

        String group = "";
        String title = null;
        StringBuilder body = new StringBuilder();
        for (Para p : paras) {
            int l = level(p.style);
            if (l > 0 && l < songLevel) {                  // artist / group heading
                flush(r, title, group, body);
                title = null;
                body.setLength(0);
                group = isIndexHeading(p.text) ? "" : p.text.trim();
            } else if (l == songLevel) {                    // new song
                flush(r, title, group, body);
                title = cleanTitle(p.text);
                body.setLength(0);
            } else if (title != null) {
                if (l > songLevel) body.append('[').append(p.text.trim()).append("]\n");   // sub-heading → section
                else body.append(p.text.replace("\t", "    ").replaceAll("\\s+$", "")).append('\n');
            }
        }
        flush(r, title, group, body);
        return r;
    }

    private static void flush(Result r, String title, String group, StringBuilder body) {
        if (title == null || title.isEmpty()) return;
        String b = body.toString().replaceAll("^(\\s*\\n)+", "").replaceAll("(\\n\\s*)+$", "\n").replaceAll("\\n{3,}", "\n\n");
        boolean chords = false;
        for (String line : b.split("\n")) if (ChordUtils.isChordLine(line) || SongParser.hasInlineChords(line)) { chords = true; break; }
        if (!chords) { r.withoutChords++; return; }
        r.songs.add(new BookSong(title, group, b));
    }
}
