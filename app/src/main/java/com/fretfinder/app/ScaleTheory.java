package com.fretfinder.app;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Scales and arpeggios on the neck: which notes, where to play them, and which finger to use.
 * Strings are numbered as everywhere in the app: 0 = low E … 5 = high E.
 */
public final class ScaleTheory {
    private ScaleTheory() {}

    /** One note to play: string, fret, pitch, finger (0 = open string) and its interval from the root. */
    public static final class Pos {
        public final int string, fret, midi, pc, finger;
        public final String interval;
        Pos(int string, int fret, int finger, String interval) {
            this.string = string; this.fret = fret;
            this.midi = Notes.STANDARD_TUNING[string] + fret;
            this.pc = Notes.pitchClass(midi);
            this.finger = finger; this.interval = interval;
        }
        @Override public String toString() { return string + ":" + fret + "(" + finger + ")"; }
    }

    /** A scale type: name and the semitones of its notes above the root. */
    public static final class Scale {
        public final String name;
        public final int[] steps;
        Scale(String name, int... steps) { this.name = name; this.steps = steps; }
        public boolean minorFeel() { for (int s : steps) if (s == 3) return true; return false; }
    }

    public static final Scale[] SCALES = {
            new Scale("Major", 0, 2, 4, 5, 7, 9, 11),
            new Scale("Natural minor", 0, 2, 3, 5, 7, 8, 10),
            new Scale("Major pentatonic", 0, 2, 4, 7, 9),
            new Scale("Minor pentatonic", 0, 3, 5, 7, 10),
            new Scale("Blues", 0, 3, 5, 6, 7, 10),
            new Scale("Harmonic minor", 0, 2, 3, 5, 7, 8, 11),
            new Scale("Dorian", 0, 2, 3, 5, 7, 9, 10),
            new Scale("Mixolydian", 0, 2, 4, 5, 7, 9, 10),
    };

    public static final String[] INTERVALS = {"Root", "Minor 2nd", "Major 2nd", "Minor 3rd", "Major 3rd", "Perfect 4th",
            "Flat 5th", "Perfect 5th", "Minor 6th", "Major 6th", "Minor 7th", "Major 7th"};

    /** Keys that are written with flats (for a major-type key; minor keys use their relative major). */
    public static boolean useFlats(int root, Scale scale) {
        int major = scale.minorFeel() ? (root + 3) % 12 : root;
        return major == 5 || major == 10 || major == 3 || major == 8 || major == 1 || major == 6;
    }

    /** Notes per string in a shape: 3 for seven-note scales (and blues), 2 for pentatonics. */
    public static int notesPerString(Scale s) { return s.steps.length <= 6 ? 2 : 3; }

    /** How many shapes (positions) the scale has: one starting on each note of the scale (blues: the 5 pentatonic boxes). */
    public static int shapeCount(Scale s) { return isBlues(s) ? 5 : s.steps.length; }

    static boolean isBlues(Scale s) { return s.steps.length == 6; }

    private static final Scale MINOR_PENT = new Scale("Minor pentatonic", 0, 3, 5, 7, 10);

    /**
     * A playable shape, low E to high E, ascending. Shape 0 starts on the root on the low E string,
     * shape k starts on the k-th note of the scale. Each string takes the next notes of the scale.
     */
    public static List<Pos> shape(int root, Scale scale, int shapeIndex) {
        if (isBlues(scale)) return bluesBox(root, shapeIndex);
        int n = scale.steps.length, nps = notesPerString(scale);
        int startPc = (root + scale.steps[shapeIndex % n]) % 12;
        int startFret = ((startPc - Notes.pitchClass(Notes.STANDARD_TUNING[0])) % 12 + 12) % 12;
        int midi = Notes.STANDARD_TUNING[0] + startFret;
        int degree = shapeIndex % n;
        int[][] frets = new int[6][nps];
        int[][] mids = new int[6][nps];
        for (int s = 0; s < 6; s++) {
            for (int i = 0; i < nps; i++) {
                mids[s][i] = midi;
                frets[s][i] = midi - Notes.STANDARD_TUNING[s];
                // next note of the scale
                int next = (degree + 1) % n;
                int step = (scale.steps[next] - scale.steps[degree] + 12) % 12;
                midi += step;
                degree = next;
            }
        }
        // keep the shape inside the first 15 frets: shift a whole octave down when it starts high
        int max = 0, min = 99;
        for (int[] row : frets) for (int f : row) { max = Math.max(max, f); min = Math.min(min, f); }
        int shift = min < 0 ? 12 : (max > 15 && min >= 12) ? -12 : 0;
        List<Pos> out = new ArrayList<Pos>();
        for (int s = 0; s < 6; s++) {
            int[] f = new int[nps];
            for (int i = 0; i < nps; i++) f[i] = frets[s][i] + shift;
            int[] fingers = nps == 3 ? fingers3(f) : null;
            for (int i = 0; i < nps; i++) {
                int iv = ((mids[s][i] - root) % 12 + 12) % 12;
                out.add(new Pos(s, f[i], fingers != null ? fingers[i] : 0, INTERVALS[iv]));
            }
        }
        if (nps == 2) return withBoxFingers(out);
        return out;
    }

    /** Three notes on one string: first finger 1, last finger 4 when the stretch allows, middle by distance. */
    static int[] fingers3(int[] f) {
        int[] r = new int[3];
        int base = f[0];
        if (base == 0) { // open string, then the other two
            r[0] = 0;
            r[1] = Math.max(1, Math.min(4, f[1]));
            r[2] = Math.max(r[1] + 1, Math.min(4, f[2]));
            if (r[2] > 4) r[2] = 4;
            return r;
        }
        int span = f[2] - base;
        r[0] = 1;
        if (span >= 4) { r[1] = f[1] - base == 1 ? 2 : 3; r[2] = 4; }
        else if (span == 3) { r[1] = f[1] - base == 1 ? 2 : 3; r[2] = 4; }
        else { r[1] = 1 + (f[1] - base); r[2] = 1 + span; }
        return r;
    }

    /** Blues: the minor pentatonic box with the flat 5th added where it falls inside the box. */
    private static List<Pos> bluesBox(int root, int shapeIndex) {
        List<Pos> box = shape(root, MINOR_PENT, shapeIndex % 5);
        int lo = 99, hi = 0;
        for (Pos p : box) { if (p.fret > 0) lo = Math.min(lo, p.fret); hi = Math.max(hi, p.fret); }
        if (lo == 99) lo = 0;
        int blue = (root + 6) % 12;
        List<Pos> out = new ArrayList<Pos>(box);
        for (int i = 0; i + 1 < box.size(); i++) {
            Pos a = box.get(i), b = box.get(i + 1);
            if (a.pc != (root + 5) % 12) continue;           // the 4th, followed by the 5th
            int midi = a.midi + 1;
            Pos add = null;
            int fa = midi - Notes.STANDARD_TUNING[a.string];
            if (fa <= Math.max(hi, lo + 3)) add = new Pos(a.string, fa, 0, INTERVALS[6]);
            else {
                int fb = midi - Notes.STANDARD_TUNING[b.string];
                if (fb >= 0) add = new Pos(b.string, fb, 0, INTERVALS[6]);
            }
            if (add != null && Notes.pitchClass(add.midi) == blue) out.add(add);
        }
        Collections.sort(out, new Comparator<Pos>() {
            @Override public int compare(Pos x, Pos y) { return x.midi - y.midi; }
        });
        return withBoxFingers(out);
    }

    /** Box shapes (pentatonic): one finger per fret from the lowest fret of the box. */
    private static List<Pos> withBoxFingers(List<Pos> in) {
        int base = 99;
        for (Pos p : in) if (p.fret > 0) base = Math.min(base, p.fret);
        int[] finger = new int[in.size()];
        for (int i = 0; i < in.size(); i++) {
            Pos p = in.get(i);
            finger[i] = p.fret == 0 ? 0 : Math.max(1, Math.min(4, p.fret - base + 1));
        }
        // on each string, higher frets need higher fingers: when two share finger 4, move the lower ones down
        for (int i = in.size() - 1; i > 0; i--) {
            Pos p = in.get(i), q = in.get(i - 1);
            if (q.string == p.string && q.fret > 0 && q.fret < p.fret && finger[i - 1] >= finger[i])
                finger[i - 1] = Math.max(1, finger[i] - 1);
        }
        List<Pos> out = new ArrayList<Pos>();
        for (int i = 0; i < in.size(); i++) {
            Pos p = in.get(i);
            out.add(new Pos(p.string, p.fret, finger[i], p.interval));
        }
        return out;
    }

    // ── chords ──────────────────────────────────────────────────────────

    public static final String[] CHORD_TYPES = {"", "m", "7", "maj7", "m7", "sus2", "sus4", "6", "m6", "9", "add9", "dim", "dim7", "m7b5", "aug"};
    public static final String[] CHORD_TYPE_NAMES = {"Major", "Minor", "7", "Maj7", "m7", "sus2", "sus4", "6", "m6", "9", "add9", "dim", "dim7", "m7♭5", "aug"};

    private static String chordInterval(ChordUtils.Tones t, int pc) {
        if (t != null) for (int i = 0; i < t.pcs.length; i++) if (t.pcs[i] == pc) return cap(t.intervals[i]);
        return t == null ? "" : INTERVALS[((pc - t.root) % 12 + 12) % 12];
    }

    private static String cap(String s) {
        if (s.equals("root")) return "Root";
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** The chord as you hold it, its notes from the low string to the high one, with fingering. */
    public static List<Pos> chordShape(String chord) {
        ChordUtils.Tones t = ChordUtils.tones(chord);
        int[] frets = ChordUtils.shape(chord).frets;
        int[] fingers = chordFingers(frets);
        List<Pos> out = new ArrayList<Pos>();
        for (int s = 0; s < 6; s++) {
            if (frets[s] < 0) continue;
            int midi = Notes.STANDARD_TUNING[s] + frets[s];
            out.add(new Pos(s, frets[s], fingers[s], chordInterval(t, Notes.pitchClass(midi))));
        }
        return out;
    }

    /** Fingers for a chord grip: a barre with finger 1 when the lowest fret repeats, else in order of fret. */
    static int[] chordFingers(final int[] frets) {
        int[] f = new int[6];
        int min = 99, fretted = 0;
        for (int x : frets) if (x > 0) { min = Math.min(min, x); fretted++; }
        int atMin = 0;
        for (int x : frets) if (x == min) atMin++;
        boolean barre = fretted >= 5 && atMin >= 2;
        List<Integer> order = new ArrayList<Integer>();
        for (int s = 0; s < 6; s++) if (frets[s] > 0 && !(barre && frets[s] == min)) order.add(s);
        Collections.sort(order, new Comparator<Integer>() {
            @Override public int compare(Integer a, Integer b) {
                return frets[a] != frets[b] ? frets[a] - frets[b] : a - b;
            }
        });
        int next = barre ? 2 : 1;
        for (int s = 0; s < 6; s++) f[s] = frets[s] <= 0 ? 0 : (barre && frets[s] == min ? 1 : 0);
        for (int s : order) f[s] = Math.min(4, next++);
        return f;
    }

    /** The chord's notes across all six strings within the grip's position, low to high, one of each pitch. */
    public static List<Pos> arpeggio(String chord) {
        ChordUtils.Tones t = ChordUtils.tones(chord);
        if (t == null) return chordShape(chord);
        int[] frets = ChordUtils.shape(chord).frets;
        int min = 99;
        for (int x : frets) if (x > 0) min = Math.min(min, x);
        boolean open = false;
        for (int x : frets) if (x == 0) open = true;
        int lo = open || min == 99 ? 0 : min, hi = lo == 0 ? 4 : lo + 3;
        List<Pos> out = new ArrayList<Pos>();
        int lastMidi = -1;
        for (int s = 0; s < 6; s++) {
            for (int fr = lo; fr <= hi; fr++) {
                int midi = Notes.STANDARD_TUNING[s] + fr;
                boolean in = false;
                for (int pc : t.pcs) if (pc == Notes.pitchClass(midi)) in = true;
                if (!in || midi <= lastMidi) continue;
                // skip a note the next string can play inside the box (keeps one note per pitch)
                int finger = fr == 0 ? 0 : Math.max(1, Math.min(4, fr - (lo == 0 ? 1 : lo) + 1));
                out.add(new Pos(s, fr, finger, chordInterval(t, Notes.pitchClass(midi))));
                lastMidi = midi;
            }
        }
        return out;
    }

    /** Ascending, descending, or up and back down (the top note once). */
    public static List<Pos> order(List<Pos> asc, int direction) {
        List<Pos> out = new ArrayList<Pos>();
        if (direction == 0) out.addAll(asc);
        else if (direction == 1) { for (int i = asc.size() - 1; i >= 0; i--) out.add(asc.get(i)); }
        else {
            out.addAll(asc);
            for (int i = asc.size() - 2; i >= 0; i--) out.add(asc.get(i));
        }
        return out;
    }
}
