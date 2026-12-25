package com.fretfinder.app;

import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns a pasted song sheet into blocks. Understands:
 *  - chords written above lyrics (most chord websites, English or Sinhala)
 *  - inline ChordPro chords: "[Am]Hello [C]there"
 *  - tab staves: "e|---0---3---|"
 *  - section headers: "[Chorus]", "Verse 1:", "Intro"
 * Pure Java so it can be tested off-device.
 */
public final class SongParser {
    private SongParser() {}

    public enum Kind { HEADER, LINE, TAB, BLANK }

    /** Measures how wide text is drawn in the editor's font, so chords land where they were typed. */
    public interface Measurer { float width(String s); }

    /** Fallback: one column per character, combining marks and joiners take no space. */
    public static final Measurer COLUMNS = new Measurer() {
        @Override public float width(String s) {
            int n = 0;
            for (int i = 0; i < s.length(); i++) {
                int t = Character.getType(s.charAt(i));
                if (t != Character.NON_SPACING_MARK && t != Character.ENCLOSING_MARK && t != Character.FORMAT) n++;
            }
            return n;
        }
    };

    public static final class Segment {
        public final String chord; // may be null
        public final String text;  // may be ""
        public Segment(String c, String t) { chord = c; text = t; }
        @Override public String toString() { return (chord == null ? "" : "[" + chord + "]") + text; }
    }

    public static final class Block {
        public final Kind kind;
        public final String text;              // HEADER
        public final List<Segment> segments;   // LINE
        public final List<String> lines;       // TAB
        public String chordLine, lyricLine;    // LINE from "chords above lyrics": the text exactly as typed
        Block(Kind k, String t, List<Segment> s, List<String> l) { kind = k; text = t; segments = s; lines = l; }
    }

    private static final Pattern TAB_LINE = Pattern.compile(
            "^\\s*[eEBGDAbgda][#b]?\\s*[|:]?[-0-9hpbrsx/\\\\~|*().^v ]{4,}$");
    private static final Pattern BRACKET_HEADER = Pattern.compile("^\\s*\\[([^\\]]+)\\]\\s*:?\\s*$");
    private static final Pattern WORD_HEADER = Pattern.compile(
            "^\\s*(intro|verse|chorus|pre-?chorus|bridge|outro|solo|interlude|ending|coda|hook|refrain|instrumental)\\b[^a-z]{0,12}(x\\s?\\d+[^a-z]{0,4})?:?\\s*$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern INLINE = Pattern.compile("\\[([^\\]\\s]+)\\]");

    static boolean isTabLine(String l) {
        if (!TAB_LINE.matcher(l).matches()) return false;
        int dashes = 0;
        for (int i = 0; i < l.length(); i++) if (l.charAt(i) == '-') dashes++;
        return dashes >= 3;
    }

    static String header(String l) {
        Matcher m = BRACKET_HEADER.matcher(l);
        if (m.matches() && !ChordUtils.isChord(m.group(1).trim())) return m.group(1).trim();
        if (WORD_HEADER.matcher(l).matches()) return l.trim().replaceAll(":$", "");
        return null;
    }

    static boolean hasInlineChords(String l) {
        Matcher m = INLINE.matcher(l);
        while (m.find()) if (ChordUtils.isChord(m.group(1))) return true;
        return false;
    }

    public static List<Block> parse(String body) { return parse(body, COLUMNS); }

    public static List<Block> parse(String body, Measurer measurer) {
        List<Block> out = new ArrayList<Block>();
        String[] lines = body.replace("\r", "").replace("\t", "    ").split("\n", -1);
        int i = 0;
        while (i < lines.length) {
            String l = rtrim(lines[i]);
            if (l.trim().isEmpty()) {
                if (out.isEmpty() || out.get(out.size() - 1).kind != Kind.BLANK)
                    out.add(new Block(Kind.BLANK, null, null, null));
                i++;
                continue;
            }
            if (isTabLine(l)) {
                List<String> tab = new ArrayList<String>();
                while (i < lines.length && isTabLine(rtrim(lines[i]))) tab.add(rtrim(lines[i++]));
                out.add(new Block(Kind.TAB, null, null, tab));
                continue;
            }
            String h = header(l);
            if (h != null) {
                out.add(new Block(Kind.HEADER, h, null, null));
                i++;
                continue;
            }
            if (hasInlineChords(l)) {
                out.add(new Block(Kind.LINE, null, inline(l), null));
                i++;
                continue;
            }
            if (ChordUtils.isChordLine(l)) {
                String next = i + 1 < lines.length ? rtrim(lines[i + 1]) : "";
                String lt = l.trim();
                boolean barLine = l.indexOf('|') >= 0 || lt.startsWith("/") || lt.startsWith("[");   // bar notation: never over lyrics
                boolean lyricBelow = !barLine && !next.trim().isEmpty() && !ChordUtils.isChordLine(next)
                        && !isTabLine(next) && header(next) == null && !hasInlineChords(next);
                Block b = new Block(Kind.LINE, null, merge(l, lyricBelow ? next : "", measurer), null);
                b.chordLine = l;
                b.lyricLine = lyricBelow ? next : null;
                out.add(b);
                i += lyricBelow ? 2 : 1;
                continue;
            }
            List<Segment> plain = new ArrayList<Segment>();
            plain.add(new Segment(null, l.trim()));
            out.add(new Block(Kind.LINE, null, plain, null));
            i++;
        }
        while (!out.isEmpty() && out.get(out.size() - 1).kind == Kind.BLANK) out.remove(out.size() - 1);
        while (!out.isEmpty() && out.get(0).kind == Kind.BLANK) out.remove(0);
        return out;
    }

    /** Chords above lyrics → segments, using the on-screen x position of each chord. */
    static List<Segment> merge(String chordLine, String lyric) { return merge(chordLine, lyric, COLUMNS); }

    static List<Segment> merge(String chordLine, String lyric, Measurer ms) {
        List<Integer> pos = new ArrayList<Integer>();
        List<String> names = new ArrayList<String>();
        Matcher m = ChordUtils.CHORD_TOKEN.matcher(chordLine);
        while (m.find()) {
            if (ChordUtils.isChord(m.group())) {
                pos.add(lyricIndexAt(lyric, ms.width(chordLine.substring(0, m.start())), ms));
                names.add(m.group());
            }
        }
        List<Segment> segs = new ArrayList<Segment>();
        int len = lyric.length();
        int first = pos.get(0);
        if (first > 0) {
            String pre = lyric.substring(0, first);
            if (!pre.trim().isEmpty()) segs.add(new Segment(null, pre));
            else first = 0;   // only indentation before the first chord
        }
        for (int k = 0; k < pos.size(); k++) {
            int a = k == 0 ? first : pos.get(k);
            int b = k + 1 < pos.size() ? pos.get(k + 1) : len;
            if (k == 0 && segs.isEmpty()) a = 0;
            segs.add(new Segment(names.get(k), lyric.substring(Math.min(a, len), Math.min(Math.max(a, b), len))));
        }
        return segs;
    }

    /**
     * The lyric index whose drawn x position is closest to x, snapped to a whole letter.
     * Never splits a Sinhala letter from its vowel sign, al-lakuna or joiner.
     */
    static int lyricIndexAt(String lyric, float x, Measurer ms) {
        if (x <= 0 || lyric.isEmpty()) return 0;
        BreakIterator it = BreakIterator.getCharacterInstance();
        it.setText(lyric);
        int best = 0;
        float bestDist = Float.MAX_VALUE;
        for (int b = it.first(); b != BreakIterator.DONE; b = it.next()) {
            if (!safeBoundary(lyric, b)) continue;
            float d = Math.abs(ms.width(lyric.substring(0, b)) - x);
            if (d < bestDist - 0.01f) { bestDist = d; best = b; }
        }
        return best;
    }

    static boolean safeBoundary(String s, int b) {
        if (b <= 0 || b >= s.length()) return true;
        char prev = s.charAt(b - 1), next = s.charAt(b);
        if (prev == '\u0DCA' || prev == '\u200D' || next == '\u200D' || next == '\u0DCA') return false;
        int t = Character.getType(next);
        return t != Character.NON_SPACING_MARK && t != Character.COMBINING_SPACING_MARK && t != Character.ENCLOSING_MARK;
    }

    /** Rebuilds a chord line after transposing, keeping each chord at the column it was typed. */
    public static String transposeLine(String chordLine, int semis) {
        if (semis == 0) return chordLine;
        StringBuilder out = new StringBuilder();
        Matcher m = Pattern.compile(ChordUtils.CHORD_TOKEN.pattern() + "|[|/\\[\\]]+").matcher(chordLine);
        while (m.find()) {
            String tok = m.group();
            if (ChordUtils.isChord(tok)) tok = ChordUtils.transpose(tok, semis, tok.length() > 1 && tok.charAt(1) == 'b');
            // keep the original column; if a longer chord pushed past it, leave one space (none next to a bar line)
            boolean bar = "|/[]".indexOf(tok.charAt(0)) >= 0 || (out.length() > 0 && "|/[]".indexOf(out.charAt(out.length() - 1)) >= 0);
            int col = out.length() > m.start() && !bar ? out.length() + 1 : Math.max(m.start(), out.length());
            while (out.length() < col) out.append(' ');
            out.append(tok);
        }
        return out.toString();
    }

    static List<Segment> inline(String l) {
        List<Segment> segs = new ArrayList<Segment>();
        Matcher m = INLINE.matcher(l);
        int last = 0;
        String chord = null;
        while (m.find()) {
            if (!ChordUtils.isChord(m.group(1))) continue;
            String text = l.substring(last, m.start());
            if (chord != null || !text.isEmpty()) segs.add(new Segment(chord, text));
            chord = m.group(1);
            last = m.end();
        }
        segs.add(new Segment(chord, l.substring(last)));
        return segs;
    }

    private static String rtrim(String s) {
        int e = s.length();
        while (e > 0 && Character.isWhitespace(s.charAt(e - 1))) e--;
        return s.substring(0, e);
    }

    // ── repeat marks: "//" at the end of a line means play it twice ("///" three times); "x2" / "(x2)" too ──

    private static final Pattern REPEAT_END = Pattern.compile("(?<![/\\-])\\s*(?:(/{2,4})|\\(?[xX×]\\s?([2-9])\\)?)\\s*$");

    /** How many times the line is played, from a repeat mark at its end; 0 if there is none. */
    public static int repeatCount(String line) {
        if (line == null) return 0;
        Matcher m = REPEAT_END.matcher(line);
        if (!m.find() || m.start() == 0) return 0;               // a mark on its own is not a line
        return m.group(1) != null ? m.group(1).length() : Integer.parseInt(m.group(2));
    }

    /** The line without its repeat mark. */
    public static String stripRepeat(String line) {
        Matcher m = REPEAT_END.matcher(line);
        return m.find() && m.start() > 0 ? line.substring(0, m.start()) : line;
    }
}
