package com.fretfinder.app;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Turns what was heard into a song sheet:
 *  - chord readings over time → clean chord changes (short blips removed)
 *  - recognised words with times → lyric lines
 *  - each chord change placed above the word sung when it happened (chords-above-lyrics, editor spacing)
 * Without words it writes a chord chart in bars. Pure Java (testable off-device).
 */
public final class SongTranscriber {
    private SongTranscriber() {}

    public static final class Frame { public final long ms; public final String chord; public Frame(long ms, String c) { this.ms = ms; chord = c; } }
    public static final class Change { public final long ms; public final String chord; public Change(long ms, String c) { this.ms = ms; chord = c; } }
    public static final class Word {
        public final String text; public final long start, end;
        public Word(String t, long s, long e) { text = t; start = s; end = e; }
    }

    /** Frames every ~100–150 ms (chord may be null for silence) → chord changes, ignoring changes shorter than minMs. */
    public static List<Change> changes(List<Frame> frames, long minMs) {
        // 1. majority vote over a small window to steady the readings
        List<String> steady = new ArrayList<String>();
        int w = 2;
        for (int i = 0; i < frames.size(); i++) {
            Map<String, Integer> count = new HashMap<String, Integer>();
            String best = frames.get(i).chord;
            int bestN = 0;
            for (int k = Math.max(0, i - w); k <= Math.min(frames.size() - 1, i + w); k++) {
                String c = frames.get(k).chord;
                if (c == null) continue;
                int n = count.containsKey(c) ? count.get(c) + 1 : 1;
                count.put(c, n);
                if (n > bestN) { bestN = n; best = c; }
            }
            steady.add(bestN >= 2 ? best : frames.get(i).chord);
        }
        // 2. runs of the same chord
        List<long[]> runs = new ArrayList<long[]>();   // {startMs, endMs}
        List<String> names = new ArrayList<String>();
        for (int i = 0; i < frames.size(); i++) {
            String c = steady.get(i);
            long t = frames.get(i).ms;
            if (c == null) continue;
            if (!names.isEmpty() && names.get(names.size() - 1).equals(c) && t - runs.get(runs.size() - 1)[1] < 1500) {
                runs.get(runs.size() - 1)[1] = t;
            } else {
                names.add(c);
                runs.add(new long[]{t, t});
            }
        }
        // 3. drop short blips, then merge neighbours that became equal
        List<Change> out = new ArrayList<Change>();
        for (int i = 0; i < names.size(); i++) {
            long len = runs.get(i)[1] - runs.get(i)[0];
            if (len < minMs && names.size() > 1) continue;
            if (!out.isEmpty() && out.get(out.size() - 1).chord.equals(names.get(i))) continue;
            out.add(new Change(runs.get(i)[0], names.get(i)));
        }
        return out;
    }

    /** Chords only: a chart with four chords per line, a blank line where the music paused. */
    public static String chordChart(List<Change> ch) {
        StringBuilder sb = new StringBuilder("[Chords]\n");
        int n = 0;
        for (int i = 0; i < ch.size(); i++) {
            if (i > 0 && ch.get(i).ms - ch.get(i - 1).ms > 12000 && n > 0) { sb.append("\n\n"); n = 0; }
            if (n == 4) { sb.append('\n'); n = 0; }
            if (n > 0) sb.append("    ");
            sb.append(ch.get(i).chord);
            n++;
        }
        return sb.append('\n').toString();
    }

    /** Words + chord changes → song sheet with chords above the words (spaced for the song editor). */
    public static String sheet(List<Change> ch, List<Word> words, SongParser.Measurer ms) {
        if (words.isEmpty()) return chordChart(ch);
        // group words into lines: break at pauses (relative to this singer's usual gap), long lines,
        // punctuation that ends a phrase, or a chord change right where a new phrase starts
        long[] gaps = new long[Math.max(1, words.size() - 1)];
        for (int i = 1; i < words.size(); i++) gaps[i - 1] = Math.max(0, words.get(i).start - words.get(i - 1).end);
        long[] sorted = gaps.clone();
        java.util.Arrays.sort(sorted);
        long median = sorted[sorted.length / 2];
        long pauseMs = Math.max(350, Math.min(900, (long) (median * 2.5)));
        List<List<Word>> lines = new ArrayList<List<Word>>();
        List<Word> cur = new ArrayList<Word>();
        int chars = 0;
        for (int i = 0; i < words.size(); i++) {
            Word w = words.get(i);
            if (!cur.isEmpty()) {
                Word prev = cur.get(cur.size() - 1);
                long gap = w.start - prev.end;
                boolean pause = gap > pauseMs;
                boolean chordHere = false;
                for (Change c : ch) if (Math.abs(c.ms - w.start) < 220) chordHere = true;
                if (chordHere && cur.size() >= 4 && gap > median * 1.6 + 60) pause = true;
                boolean full = cur.size() >= 9 || chars + w.text.length() > 40;
                boolean phrase = prev.text.matches(".*[.!?,;]$") && cur.size() >= 3;
                if (pause || full || phrase) { lines.add(cur); cur = new ArrayList<Word>(); chars = 0; }
            }
            cur.add(w);
            chars += w.text.length() + 1;
        }
        if (!cur.isEmpty()) lines.add(cur);

        float spaceW = Math.max(1e-4f, ms.width(" "));
        StringBuilder out = new StringBuilder();
        int ci = 0;
        // intro: chords before the first word
        StringBuilder intro = new StringBuilder();
        long firstWord = lines.get(0).get(0).start;
        while (ci < ch.size() && ch.get(ci).ms < firstWord - 400) {
            if (intro.length() > 0) intro.append("    ");
            intro.append(ch.get(ci).chord);
            ci++;
        }
        if (intro.length() > 0) out.append("[Intro]\n").append(intro).append("\n\n[Verse 1]\n");
        String active = ci > 0 ? ch.get(ci - 1).chord : null;

        for (int li = 0; li < lines.size(); li++) {
            List<Word> line = lines.get(li);
            long lineStart = line.get(0).start;
            long nextStart = li + 1 < lines.size() ? lines.get(li + 1).get(0).start : Long.MAX_VALUE;
            if (li > 0 && lineStart - lines.get(li - 1).get(lines.get(li - 1).size() - 1).end > 3500) out.append('\n');

            // lyric text and where each word starts
            StringBuilder lyric = new StringBuilder();
            int[] at = new int[line.size()];
            for (int k = 0; k < line.size(); k++) {
                if (k > 0) lyric.append(' ');
                at[k] = lyric.length();
                lyric.append(line.get(k).text);
            }
            String text = lyric.toString();

            StringBuilder chords = new StringBuilder();
            boolean any = false;
            // the chord already ringing when the line starts
            boolean changeAtStart = ci < ch.size() && ch.get(ci).ms <= lineStart + 250;
            if (!changeAtStart && active != null) { place(chords, 0, active); any = true; }
            while (ci < ch.size() && ch.get(ci).ms < nextStart - 250) {
                Change c = ch.get(ci);
                int col;
                int wi = -1;
                for (int k = 0; k < line.size(); k++) if (line.get(k).end > c.ms - 150) { wi = k; break; }
                if (wi < 0) {
                    col = Math.round(ms.width(text) / spaceW) + 2;
                } else {
                    // after the word started? place it on the next word if closer
                    Word w = line.get(wi);
                    if (c.ms > w.start + (w.end - w.start) * 0.6f && wi + 1 < line.size()) wi++;
                    col = Math.round(ms.width(text.substring(0, at[wi])) / spaceW);
                }
                place(chords, col, c.chord);
                active = c.chord;
                any = true;
                ci++;
            }
            if (any) out.append(chords).append('\n');
            out.append(text).append('\n');
        }
        // chords after the last word
        StringBuilder outro = new StringBuilder();
        while (ci < ch.size()) { if (outro.length() > 0) outro.append("    "); outro.append(ch.get(ci++).chord); }
        if (outro.length() > 0) out.append("\n[Outro]\n").append(outro).append('\n');
        return out.toString();
    }

    private static void place(StringBuilder sb, int col, String tok) {
        col = Math.max(col, sb.length() == 0 ? 0 : sb.length() + 1);
        while (sb.length() < col) sb.append(' ');
        sb.append(tok);
    }
}
