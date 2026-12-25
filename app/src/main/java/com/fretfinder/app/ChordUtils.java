package com.fretfinder.app;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Chord-name parsing, transposing and fingering shapes. Pure Java (unit-testable). */
public final class ChordUtils {
    private ChordUtils() {}

    private static final Pattern CHORD = Pattern.compile(
            "^([A-G])([#b]?)((?:maj|min|m|M|dim|aug|sus|add|[0-9]|\\+|°|ø|\\(|\\)|[#b](?=[0-9]))*)(?:/([A-G][#b]?))?$");

    /** Tokens that may appear on a chord line without being chords. */
    private static final Pattern FILLER = Pattern.compile(
            "^(\\||\\|\\||-+|/|%|x\\d+|\\(x\\d+\\)|\\d+x|N\\.?C\\.?|\\(|\\)|\\.+|:)$", Pattern.CASE_INSENSITIVE);

    public static boolean isChord(String token) {
        return CHORD.matcher(token).matches();
    }

    /**
     * One chord-sized token: anything between spaces, bar lines (| or /) and brackets, keeping a slash chord whole
     * ("C/G" is one chord, but in "/C/-/Dm/" the slashes are bar lines).
     */
    public static final Pattern CHORD_TOKEN = Pattern.compile("[A-G][^\\s|\\[\\]/]*(?:/[A-G][#b]?(?![^\\s|\\[\\]/]))?|[^\\s|\\[\\]/]+");

    /** True when every token on the line is a chord (or filler like "|" or "x2"), with at least one chord. */
    public static boolean isChordLine(String line) {
        String t = line.trim();
        if (t.isEmpty()) return false;
        int chords = 0;
        // bar notation counts too: "|Dm |- |C |", "[/C/-/Dm/-/]", "/G/-/C/-/ //"
        Matcher m = CHORD_TOKEN.matcher(t);
        while (m.find()) {
            String tok = m.group();
            if (isChord(tok)) chords++;
            else if (!FILLER.matcher(tok).matches()) return false;
        }
        return chords > 0;
    }

    public static int rootPitchClass(String chord) {
        Matcher m = CHORD.matcher(chord);
        if (!m.matches()) return -1;
        return pc(m.group(1) + m.group(2));
    }

    private static int pc(String note) {
        int base;
        switch (note.charAt(0)) {
            case 'C': base = 0; break;
            case 'D': base = 2; break;
            case 'E': base = 4; break;
            case 'F': base = 5; break;
            case 'G': base = 7; break;
            case 'A': base = 9; break;
            default:  base = 11;
        }
        if (note.length() > 1) base += note.charAt(1) == '#' ? 1 : -1;
        return ((base % 12) + 12) % 12;
    }

    /** Transpose by semitones. Keeps the suffix; uses flats if requested. */
    public static String transpose(String chord, int semis, boolean flats) {
        if (semis == 0) return chord;
        Matcher m = CHORD.matcher(chord);
        if (!m.matches()) return chord;
        String[] names = flats ? Notes.FLATS : Notes.SHARPS;
        String out = names[(pc(m.group(1) + m.group(2)) + semis + 1200) % 12] + m.group(3);
        if (m.group(4) != null) out += "/" + names[(pc(m.group(4)) + semis + 1200) % 12];
        return out;
    }

    // ── Capo and difficulty ──────────────────────────────────────────────

    /** 0 = open chord, 2 = F (small barre), 3 = full barre shape. */
    public static int difficulty(String chord) {
        Shape s = shape(chord);
        if (s == null) return 0;
        String key = Notes.SHARPS[rootPitchClass(chord)] + s.quality;
        if (OPEN.containsKey(key)) return key.equals("F") ? 2 : 0;
        return 3;
    }

    /** One capo option for a song: the shapes you'd play and how hard they are. */
    public static final class CapoOption {
        public final int capo;
        public final List<String> shapes;
        public final int barres;
        public final float score;
        CapoOption(int capo, List<String> shapes, int barres, float score) {
            this.capo = capo; this.shapes = shapes; this.barres = barres; this.score = score;
        }
    }

    /**
     * Ranks capo 0..maxCapo for a song's chords (as they sound after any key change).
     * Fewer barre chords wins; a lower capo breaks ties.
     */
    public static List<CapoOption> capoOptions(java.util.Collection<String> soundingChords, int maxCapo) {
        List<CapoOption> out = new java.util.ArrayList<CapoOption>();
        for (int c = 0; c <= maxCapo; c++) {
            java.util.LinkedHashSet<String> shapes = new java.util.LinkedHashSet<String>();
            for (String ch : soundingChords) shapes.add(transpose(ch, -c, ch.length() > 1 && ch.charAt(1) == 'b'));
            int barres = 0;
            float score = 0;
            for (String sh : shapes) {
                int d = difficulty(sh);
                score += d;
                if (d >= 2) barres++;
            }
            out.add(new CapoOption(c, new java.util.ArrayList<String>(shapes), barres, score + c * 0.15f));
        }
        return out;
    }

    public static CapoOption easiest(List<CapoOption> opts) {
        CapoOption best = null;
        for (CapoOption o : opts) if (best == null || o.score < best.score) best = o;
        return best;
    }

    // ── Chord tones ──────────────────────────────────────────────────────

    /** The notes in a chord: pitch classes (root first) and interval names, from its full name. */
    public static final class Tones {
        public final int root, bass;          // bass = -1 unless a slash chord
        public final int[] pcs;
        public final String[] intervals;
        Tones(int root, int bass, int[] pcs, String[] iv) { this.root = root; this.bass = bass; this.pcs = pcs; intervals = iv; }
    }

    public static Tones tones(String chord) {
        Matcher m = CHORD.matcher(chord);
        if (!m.matches()) return null;
        int root = pc(m.group(1) + m.group(2));
        String q = (m.group(3) == null ? "" : m.group(3)).replace("(", "").replace(")", "");
        java.util.LinkedHashMap<Integer, String> iv = new java.util.LinkedHashMap<Integer, String>();
        iv.put(0, "root");
        boolean minor = (q.startsWith("m") && !q.startsWith("maj")) || q.startsWith("min");
        boolean dim = q.contains("dim") || q.contains("°"), half = q.contains("ø") || q.contains("m7b5");
        boolean aug = q.contains("aug") || q.contains("+") || q.contains("#5");
        if (q.contains("sus2")) iv.put(2, "2nd");
        else if (q.contains("sus")) iv.put(5, "4th");
        else iv.put(minor || dim || half ? 3 : 4, minor || dim || half ? "minor 3rd" : "major 3rd");
        if (dim || half || q.contains("b5")) iv.put(6, "flat 5th");
        else if (aug) iv.put(8, "sharp 5th");
        else iv.put(7, "5th");
        if (q.equals("5")) { iv.clear(); iv.put(0, "root"); iv.put(7, "5th"); }
        boolean ext = q.matches(".*(7|9|11|13).*") && !q.contains("add");
        if (q.contains("6") && !q.contains("13")) iv.put(9, "6th");
        if (dim && q.contains("7")) iv.put(9, "dim 7th");
        else if (q.contains("maj7") || q.contains("maj9") || q.contains("M7") || q.contains("maj13")) iv.put(11, "major 7th");
        else if (ext) iv.put(10, "7th");
        if (q.contains("9")) iv.put(q.contains("b9") ? 1 : q.contains("#9") ? 3 : 2, q.contains("b9") ? "flat 9th" : q.contains("#9") ? "sharp 9th" : "9th");
        if (q.contains("11")) iv.put(5, "11th");
        if (q.contains("13")) iv.put(9, "13th");
        int[] pcs = new int[iv.size()];
        String[] names = new String[iv.size()];
        int i = 0;
        for (java.util.Map.Entry<Integer, String> e : iv.entrySet()) { pcs[i] = (root + e.getKey()) % 12; names[i] = e.getValue(); i++; }
        int bass = m.group(4) != null ? pc(m.group(4)) : -1;
        return new Tones(root, bass, pcs, names);
    }

    // ── Shapes ───────────────────────────────────────────────────────────

    /** Result of a shape lookup: frets low E → high E, -1 = muted. */
    public static final class Shape {
        public final int[] frets;
        public final String quality;     // the simplified quality actually shown
        public final boolean simplified; // true when the original suffix was reduced
        Shape(int[] f, String q, boolean s) { frets = f; quality = q; simplified = s; }
    }

    private static final Map<String, int[]> OPEN = new HashMap<String, int[]>();
    private static void o(String name, int... f) { OPEN.put(name, f); }
    static {
        final int X = -1;
        o("C", X, 3, 2, 0, 1, 0);   o("C7", X, 3, 2, 3, 1, 0);  o("Cmaj7", X, 3, 2, 0, 0, 0);
        o("D", X, X, 0, 2, 3, 2);   o("Dm", X, X, 0, 2, 3, 1);  o("D7", X, X, 0, 2, 1, 2);
        o("Dmaj7", X, X, 0, 2, 2, 2); o("Dm7", X, X, 0, 2, 1, 1); o("Dsus2", X, X, 0, 2, 3, 0);
        o("Dsus4", X, X, 0, 2, 3, 3);
        o("E", 0, 2, 2, 1, 0, 0);   o("Em", 0, 2, 2, 0, 0, 0);  o("E7", 0, 2, 0, 1, 0, 0);
        o("Em7", 0, 2, 2, 0, 3, 0); o("Esus4", 0, 2, 2, 2, 0, 0); o("Emaj7", 0, 2, 1, 1, 0, 0);
        o("F", 1, 3, 3, 2, 1, 1);   o("Fmaj7", X, X, 3, 2, 1, 0);
        o("G", 3, 2, 0, 0, 0, 3);   o("G7", 3, 2, 0, 0, 0, 1);  o("Gmaj7", 3, 2, 0, 0, 0, 2);
        o("Gsus4", 3, 3, 0, 0, 1, 3);
        o("A", X, 0, 2, 2, 2, 0);   o("Am", X, 0, 2, 2, 1, 0);  o("A7", X, 0, 2, 0, 2, 0);
        o("Am7", X, 0, 2, 0, 1, 0); o("Amaj7", X, 0, 2, 1, 2, 0); o("Asus2", X, 0, 2, 2, 0, 0);
        o("Asus4", X, 0, 2, 2, 3, 0);
        o("B7", X, 2, 1, 2, 0, 2);
    }

    // Movable shapes as offsets from the barre fret. -1 = muted.
    private static final Map<String, int[]> E_SHAPE = new HashMap<String, int[]>();
    private static final Map<String, int[]> A_SHAPE = new HashMap<String, int[]>();
    static {
        final int X = -1;
        E_SHAPE.put("", new int[]{0, 2, 2, 1, 0, 0});
        E_SHAPE.put("m", new int[]{0, 2, 2, 0, 0, 0});
        E_SHAPE.put("7", new int[]{0, 2, 0, 1, 0, 0});
        E_SHAPE.put("m7", new int[]{0, 2, 0, 0, 0, 0});
        E_SHAPE.put("sus4", new int[]{0, 2, 2, 2, 0, 0});
        A_SHAPE.put("", new int[]{X, 0, 2, 2, 2, 0});
        A_SHAPE.put("m", new int[]{X, 0, 2, 2, 1, 0});
        A_SHAPE.put("7", new int[]{X, 0, 2, 0, 2, 0});
        A_SHAPE.put("m7", new int[]{X, 0, 2, 0, 1, 0});
        A_SHAPE.put("maj7", new int[]{X, 0, 2, 1, 2, 0});
        A_SHAPE.put("sus2", new int[]{X, 0, 2, 2, 0, 0});
        A_SHAPE.put("sus4", new int[]{X, 0, 2, 2, 3, 0});
        A_SHAPE.put("dim", new int[]{X, 0, 1, 2, 1, X});
    }

    /** Reduce any suffix to one we have shapes for. */
    static String simplify(String suffix) {
        String s = suffix.replace("(", "").replace(")", "");
        if (s.isEmpty() || s.equals("M") || s.equals("5") || s.equals("add9") || s.equals("6")) return "";
        if (s.equals("m") || s.equals("min") || s.equals("madd9") || s.equals("m6")) return "m";
        if (s.contains("maj7") || s.equals("M7") || s.contains("maj9")) return "maj7";
        if (s.contains("dim") || s.contains("°") || s.contains("ø")) return "dim";
        if (s.contains("sus2")) return "sus2";
        if (s.contains("sus")) return "sus4";
        boolean minor = (s.startsWith("m") && !s.startsWith("maj")) || s.startsWith("min");
        boolean seventhish = s.matches(".*(7|9|11|13).*");
        if (minor) return seventhish ? "m7" : "m";
        if (seventhish) return "7";
        return "";
    }

    public static Shape shape(String chord) {
        Matcher m = CHORD.matcher(chord);
        if (!m.matches()) return null;
        int root = pc(m.group(1) + m.group(2));
        String suffix = m.group(3) == null ? "" : m.group(3);
        String q = simplify(suffix);
        boolean simplified = !q.equals(suffix.replace("min", "m"));

        String key = Notes.SHARPS[root] + q;
        if (OPEN.containsKey(key)) return new Shape(OPEN.get(key).clone(), q, simplified);

        int eFret = ((root - 4) % 12 + 12) % 12;   // E string root
        int aFret = ((root - 9) % 12 + 12) % 12;   // A string root
        int[] eOff = E_SHAPE.get(q), aOff = A_SHAPE.get(q);
        boolean useE = eOff != null && eFret >= 1 && (aOff == null || eFret <= aFret || aFret == 0);
        int[] off = useE ? eOff : aOff;
        int base = useE ? eFret : aFret;
        if (off == null) { off = A_SHAPE.get(""); base = aFret; simplified = true; q = ""; }
        int[] f = new int[6];
        for (int i = 0; i < 6; i++) f[i] = off[i] < 0 ? -1 : off[i] + base;
        return new Shape(f, q, simplified);
    }
}
