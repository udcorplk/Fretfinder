package com.fretfinder.app;

import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Turns words read from a photo (text + position) back into a song sheet:
 * lines in reading order, blank lines between verses, and each chord placed
 * above the letter it sits over in the photo, spaced for the song editor's font.
 * Pure Java so it can be tested off-device.
 */
public final class OcrLayout {
    private OcrLayout() {}

    public static final class Word {
        public final String text;
        public final float x0, y0, x1, y1;
        public Word(String text, float x0, float y0, float x1, float y1) {
            this.text = text; this.x0 = x0; this.y0 = y0; this.x1 = x1; this.y1 = y1;
        }
        float cy() { return (y0 + y1) / 2f; }
        float h() { return y1 - y0; }
    }

    private static final class Line {
        final List<Word> words = new ArrayList<Word>();
        float cySum;
        float cy() { return cySum / words.size(); }
        String text;            // built lyric text (single spaces)
        int[] starts;           // start index of each word in text
    }

    public static String rebuild(List<Word> input, SongParser.Measurer ms) {
        List<Word> words = new ArrayList<Word>();
        for (Word w : input) if (!w.text.trim().isEmpty() && w.x1 > w.x0 && w.y1 > w.y0) words.add(w);
        if (words.isEmpty()) return "";

        float[] hs = new float[words.size()];
        for (int i = 0; i < hs.length; i++) hs[i] = words.get(i).h();
        float medH = median(hs);

        // group into lines by vertical centre
        Collections.sort(words, new Comparator<Word>() {
            @Override public int compare(Word a, Word b) { return Float.compare(a.cy(), b.cy()); }
        });
        List<Line> lines = new ArrayList<Line>();
        for (Word w : words) {
            Line best = null;
            for (int i = Math.max(0, lines.size() - 3); i < lines.size(); i++) {
                Line l = lines.get(i);
                if (Math.abs(l.cy() - w.cy()) <= medH * 0.55f && !overlapsX(l, w)) best = l;
            }
            if (best == null) { best = new Line(); lines.add(best); }
            best.words.add(w);
            best.cySum += w.cy();
        }
        Collections.sort(lines, new Comparator<Line>() {
            @Override public int compare(Line a, Line b) { return Float.compare(a.cy(), b.cy()); }
        });
        for (Line l : lines) {
            Collections.sort(l.words, new Comparator<Word>() {
                @Override public int compare(Word a, Word b) { return Float.compare(a.x0, b.x0); }
            });
            StringBuilder sb = new StringBuilder();
            l.starts = new int[l.words.size()];
            for (int i = 0; i < l.words.size(); i++) {
                if (i > 0) sb.append(' ');
                l.starts[i] = sb.length();
                sb.append(l.words.get(i).text);
            }
            l.text = sb.toString();
        }

        // average letter width in the photo, from plain Latin words
        List<Float> cw = new ArrayList<Float>();
        float minX = Float.MAX_VALUE;
        for (Word w : words) {
            minX = Math.min(minX, w.x0);
            if (w.text.length() >= 2 && w.text.matches("[A-Za-z0-9#]+")) cw.add((w.x1 - w.x0) / w.text.length());
        }
        float charW = cw.isEmpty() ? medH * 0.55f : median(toArray(cw));

        // typical gap between lines, to put blank lines between verses
        float[] gaps = new float[Math.max(1, lines.size() - 1)];
        for (int i = 1; i < lines.size(); i++) gaps[i - 1] = lines.get(i).cy() - lines.get(i - 1).cy();
        float medGap = lines.size() > 1 ? median(gaps) : medH * 1.5f;

        float spaceW = Math.max(0.0001f, ms.width(" "));
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < lines.size(); i++) {
            Line l = lines.get(i);
            if (i > 0 && lines.get(i).cy() - lines.get(i - 1).cy() > medGap * 1.7f) out.append('\n');
            boolean chordLine = ChordUtils.isChordLine(l.text);
            Line below = i + 1 < lines.size() ? lines.get(i + 1) : null;
            boolean lyricBelow = below != null && !ChordUtils.isChordLine(below.text) && SongParser.header(below.text) == null
                    && below.cy() - l.cy() < medGap * 1.7f;
            if (chordLine && lyricBelow) out.append(chordsOver(l, below, ms, spaceW, charW));
            else if (chordLine) out.append(chordsByColumn(l, minX, charW));
            else out.append(l.text);
            out.append('\n');
        }
        return out.toString().replaceAll("\\n+$", "\n");
    }

    /** Chord line positioned over the lyric below it, in editor columns. */
    static String chordsOver(Line chords, Line lyric, SongParser.Measurer ms, float spaceW, float charW) {
        StringBuilder sb = new StringBuilder();
        for (Word c : chords.words) {
            float x = c.x0;
            int col;
            int idx = lyricIndexForX(lyric, x);
            if (idx >= 0) {
                col = Math.round(ms.width(lyric.text.substring(0, idx)) / spaceW);
            } else {
                Word last = lyric.words.get(lyric.words.size() - 1);
                int extra = Math.max(1, Math.round((x - last.x1) / charW));
                col = Math.round(ms.width(lyric.text) / spaceW) + extra;
            }
            place(sb, col, c.text);
        }
        return sb.toString();
    }

    static String chordsByColumn(Line chords, float minX, float charW) {
        StringBuilder sb = new StringBuilder();
        for (Word c : chords.words) place(sb, Math.max(0, Math.round((c.x0 - minX) / charW)), c.text);
        return sb.toString();
    }

    private static void place(StringBuilder sb, int col, String tok) {
        col = Math.max(col, sb.length() == 0 ? 0 : sb.length() + 1);
        while (sb.length() < col) sb.append(' ');
        sb.append(tok);
    }

    /** Index in the lyric text under photo x, snapped to a whole letter; -1 if past the end. */
    static int lyricIndexForX(Line lyric, float x) {
        List<Word> ws = lyric.words;
        for (int i = 0; i < ws.size(); i++) {
            Word w = ws.get(i);
            if (x < w.x0) {
                if (i == 0) return 0;
                Word prev = ws.get(i - 1);
                // in the gap: belongs to the next word unless clearly closer to the previous one's end
                return (x - prev.x1) < (w.x0 - x) * 0.5f ? lyric.starts[i - 1] + prev.text.length() : lyric.starts[i];
            }
            if (x <= w.x1) {
                int[] b = graphemeStarts(w.text);
                float frac = (x - w.x0) / Math.max(1e-3f, w.x1 - w.x0);
                int g = Math.min(b.length - 1, Math.round(frac * b.length - 0.15f));
                return lyric.starts[i] + b[Math.max(0, g)];
            }
        }
        return -1;
    }

    static int[] graphemeStarts(String s) {
        BreakIterator it = BreakIterator.getCharacterInstance();
        it.setText(s);
        List<Integer> out = new ArrayList<Integer>();
        for (int b = it.first(); b != BreakIterator.DONE && b < s.length(); b = it.next())
            if (SongParser.safeBoundary(s, b)) out.add(b);
        if (out.isEmpty()) out.add(0);
        int[] a = new int[out.size()];
        for (int i = 0; i < a.length; i++) a[i] = out.get(i);
        return a;
    }

    private static boolean overlapsX(Line l, Word w) {
        for (Word o : l.words) if (w.x0 < o.x1 - 2 && w.x1 > o.x0 + 2) return true;
        return false;
    }

    private static float[] toArray(List<Float> l) {
        float[] a = new float[l.size()];
        for (int i = 0; i < a.length; i++) a[i] = l.get(i);
        return a;
    }

    private static float median(float[] a) {
        float[] c = a.clone();
        Arrays.sort(c);
        return c.length == 0 ? 0 : c[c.length / 2];
    }
}
