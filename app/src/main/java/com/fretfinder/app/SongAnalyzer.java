package com.fretfinder.app;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Works out a song's chords from a whole recording, after it has been made (not live):
 *  1. a semitone spectrum per frame, "whitened" so broadband noise (fans, traffic, crowd) drops out;
 *  2. a median over ~1.2 s on each note, so only sustained notes survive (drum hits, claps, talking and
 *     short noises are removed; held chords and sung notes stay);
 *  3. music detection: frames where sustained, chord-like notes stand well above the room's noise floor;
 *     everything else (talking, silence, noise) gets no chord, and is left out of speech-to-text too;
 *  4. the song's key from all the music, then each frame scored against major, minor and 7th chords
 *     (with the bass note and the key as hints);
 *  5. a Viterbi pass that only changes chord when the new chord is clearly and steadily there.
 * Pure Java (testable off-device).
 */
public final class SongAnalyzer {
    private SongAnalyzer() {}

    public static final int N = 8192, HOP = 2048;

    public static final class Result {
        public final List<SongTranscriber.Frame> frames;   // one per hop; chord null where there is no music
        public final List<long[]> music;                    // {startMs, endMs} stretches with music
        public final String key;                            // e.g. "D minor", or null
        Result(List<SongTranscriber.Frame> f, List<long[]> m, String k) { frames = f; music = m; key = k; }
    }

    public interface Progress { void at(float fraction); }

    /** Per-frame features of the last analysis (for tuning tests). */
    static float[][] debug;

    private static final int M_LO = 31, M_HI = 96;              // G1 … C7 analysed
    private static final String[] QUAL = {"", "m", "7"};
    private static final int[][] IV = {{0, 4, 7}, {0, 3, 7}, {0, 4, 7, 10}};
    private static final float[] QPRIOR = {0f, 0f, -0.035f};
    private static final int NCH = 12 * QUAL.length;

    // Krumhansl–Kessler key profiles
    private static final double[] MAJ = {6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88};
    private static final double[] MIN = {6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17};

    public static Result analyze(short[] audio, int samples, int sr, Progress progress) {
        int frames = samples < N ? 0 : 1 + (samples - N) / HOP;
        int nm = M_HI - M_LO + 1;
        float[][] amp = new float[frames][];      // semitone amplitudes
        float[][] white = new float[frames][];    // above the local spectral floor
        float[] db = new float[frames];

        // bin → semitone map (triangular weights), once
        int kMax = Math.min(N / 2 - 1, (int) (midiHz(M_HI + 0.5) * N / sr) + 1);
        int kMin = Math.max(1, (int) (midiHz(M_LO - 0.5) * N / sr));
        int[] binM = new int[kMax + 1];
        float[] binW = new float[kMax + 1];
        for (int k = kMin; k <= kMax; k++) {
            double midi = 69 + 12 * Math.log(k * (double) sr / N / 440.0) / Math.log(2);
            int m = (int) Math.round(midi);
            binM[k] = m - M_LO;
            binW[k] = (float) Math.max(0, 1 - 2 * Math.abs(midi - m) * 0.8);
        }
        float[] win = new float[N];
        for (int i = 0; i < N; i++) win[i] = (float) (0.5 - 0.5 * Math.cos(2 * Math.PI * i / (N - 1)));
        float[] re = new float[N], im = new float[N];

        for (int f = 0; f < frames; f++) {
            int off = f * HOP;
            double e = 0;
            for (int i = 0; i < N; i++) { float v = audio[off + i] / 32768f; e += v * v; re[i] = v * win[i]; im[i] = 0; }
            db[f] = (float) (10 * Math.log10(e / N + 1e-12));
            ChordDetector.fft(re, im);
            float[] p = new float[nm];
            for (int k = kMin; k <= kMax; k++) {
                int m = binM[k];
                if (m < 0 || m >= nm || binW[k] <= 0) continue;
                p[m] += binW[k] * (re[k] * re[k] + im[k] * im[k]);
            }
            float[] a = new float[nm];
            for (int m = 0; m < nm; m++) a[m] = (float) Math.sqrt(p[m]);
            amp[f] = a;
            // whitening: subtract the local floor (median of ±6 semitones) so only peaks remain
            float[] w = new float[nm];
            float[] tmp = new float[13];
            for (int m = 0; m < nm; m++) {
                int c = 0;
                for (int j = Math.max(0, m - 6); j <= Math.min(nm - 1, m + 6); j++) tmp[c++] = a[j];
                Arrays.sort(tmp, 0, c);
                float floor = tmp[c / 2];
                w[m] = Math.max(0, a[m] - 1.15f * floor);
            }
            white[f] = w;
            if (progress != null && (f & 63) == 0) progress.at(0.7f * f / Math.max(1, frames));
        }

        // sustained notes only: median over 9 frames (~1.2 s) on each semitone
        float[][] held = new float[frames][nm];
        float[] tmp = new float[9];
        for (int m = 0; m < nm; m++) {
            for (int f = 0; f < frames; f++) {
                int c = 0;
                for (int j = Math.max(0, f - 4); j <= Math.min(frames - 1, f + 4); j++) tmp[c++] = white[j][m];
                Arrays.sort(tmp, 0, c);
                held[f][m] = tmp[c / 2];
            }
        }

        // chroma (treble 48–84, bass 33–55) with loudness-relative log compression
        float[] heldSum = new float[frames];
        for (int f = 0; f < frames; f++) for (int m = 0; m < nm; m++) heldSum[f] += held[f][m];
        float ref = Math.max(1e-6f, percentile(heldSum, 0.9f) / 12f);
        float[][] chroma = new float[frames][12], bass = new float[frames][12];
        float[] tonal = new float[frames], spread = new float[frames];
        for (int f = 0; f < frames; f++) {
            float tot = 0, heldTot = 0;
            for (int m = 0; m < nm; m++) {
                int midi = m + M_LO, pc = midi % 12;
                float h = held[f][m];
                tot += amp[f][m];
                heldTot += h;
                if (midi >= 45 && midi <= 88) chroma[f][pc] += h * (midi > 79 ? 0.6f : 1f);
                if (midi >= 33 && midi <= 55) bass[f][pc] += h;
            }
            tonal[f] = heldTot / Math.max(1e-9f, tot);
            int strong = 0;
            float cmax = 0;
            for (int i = 0; i < 12; i++) { chroma[f][i] = (float) Math.log1p(chroma[f][i] / ref); cmax = Math.max(cmax, chroma[f][i]); }
            for (int i = 0; i < 12; i++) if (chroma[f][i] > 0.35f * cmax && cmax > 0) strong++;
            spread[f] = strong;
            normalize(chroma[f]);
            float bmax = 0;
            for (float v : bass[f]) bmax = Math.max(bmax, v);
            if (bmax > 0) for (int i = 0; i < 12; i++) bass[f][i] /= bmax;
        }

        // music detection: clearly above the quietest moments, mostly sustained notes, at least two notes at once.
        // Talking, claps and drums barely survive the 1.2 s median, so they score low on "tonal".
        float floorDb = percentile(db, 0.5f) - 24;   // typical level of the recording, minus 24 dB
        float[] chordness = new float[frames];
        debug = new float[frames][];
        for (int f = 0; f < frames; f++) {
            chordness[f] = bestTemplate(chroma[f]);
            debug[f] = new float[]{db[f] - floorDb, tonal[f], spread[f], chordness[f], db[f]};
        }
        boolean[] music = detectMusic(db, tonal, spread, chordness, floorDb, 0.24f);
        int on = 0;
        for (boolean b : music) if (b) on++;
        if (on < frames / 10) {   // quiet or busy recording: be more lenient, but only if that finds a real stretch of song
            boolean[] loose = detectMusic(db, tonal, spread, chordness, floorDb, 0.17f);
            int on2 = 0;
            for (boolean b : loose) if (b) on2++;
            if (on2 >= frames / 4) music = loose;
        }

        // key: from the music in the ~30 s around each moment (handles medleys and key changes); overall key for the label
        double[][] pre = new double[frames + 1][12];
        for (int f = 0; f < frames; f++)
            for (int i = 0; i < 12; i++) pre[f + 1][i] = pre[f][i] + (music[f] ? chroma[f][i] : 0);
        int[] overall = bestKey(pre[frames]);
        int[] keyAt = new int[frames];
        final int half = 117;                 // ±15 s
        int[] cache = null;
        for (int f = 0; f < frames; f++) {
            if (!music[f]) { keyAt[f] = -1; continue; }
            if ((f & 7) == 0 || cache == null) {
                double[] w = new double[12];
                int lo = Math.max(0, f - half), hi = Math.min(frames, f + half);
                for (int i = 0; i < 12; i++) w[i] = pre[hi][i] - pre[lo][i];
                cache = bestKey(w);
            }
            keyAt[f] = cache[0] < 0 ? -1 : cache[0] * 2 + cache[1];
        }
        float[][] keyBonusFor = new float[24][];
        for (int k = 0; k < 24; k++) keyBonusFor[k] = keyBonus(k / 2, k % 2 == 1);

        // per-frame chord scores
        float[][] score = new float[frames][NCH];
        float[][] tmpl = templates();
        for (int f = 0; f < frames; f++) {
            if (!music[f]) continue;
            for (int c = 0; c < NCH; c++) {
                int root = c / QUAL.length, q = c % QUAL.length;
                float s = dot(chroma[f], tmpl[c]) + QPRIOR[q] + (keyAt[f] < 0 ? 0 : keyBonusFor[keyAt[f]][c]);
                s += 0.12f * bass[f][root];                        // bass on the root
                s -= 0.04f * maxOff(bass[f], root, IV[q]);          // strong bass on a note not in the chord
                score[f][c] = s;
            }
            if (progress != null && (f & 255) == 0) progress.at(0.7f + 0.2f * f / Math.max(1, frames));
        }

        // Viterbi: stay unless the new chord is clearly better for a while (~0.5 s)
        final float scale = 50f, change = 13f;
        int[] label = new int[frames];
        Arrays.fill(label, -1);
        int f = 0;
        while (f < frames) {
            if (!music[f]) { f++; continue; }
            int s0 = f;
            while (f < frames && music[f]) f++;
            viterbi(score, s0, f, scale, change, label);
        }

        List<SongTranscriber.Frame> out = new ArrayList<SongTranscriber.Frame>(frames);
        for (int i = 0; i < frames; i++) {
            long ms = ((long) i * HOP + N / 2) * 1000L / sr;
            String name = label[i] < 0 ? null : Notes.SHARPS[label[i] / QUAL.length] + QUAL[label[i] % QUAL.length];
            out.add(new SongTranscriber.Frame(ms, name));
        }
        List<long[]> segs = new ArrayList<long[]>();
        for (int i = 0; i < frames; i++) {
            if (!music[i]) continue;
            int s = i;
            while (i < frames && music[i]) i++;
            long a = Math.max(0, (long) s * HOP * 1000L / sr - 300);
            long b = Math.min((long) samples * 1000L / sr, ((long) (i - 1) * HOP + N) * 1000L / sr + 300);
            segs.add(new long[]{a, b});
        }
        if (progress != null) progress.at(1f);
        String key = overall[0] < 0 ? null : Notes.SHARPS[overall[0]] + (overall[1] == 1 ? " minor" : " major");
        return new Result(out, segs, key);
    }

    /** {root, minor?1:0} of the best-matching key, or {-1,0} if nothing fits well. */
    private static int[] bestKey(double[] c) {
        double sum = 0;
        for (double v : c) sum += v;
        if (sum <= 0) return new int[]{-1, 0};
        int root = -1, minor = 0;
        double best = 0.5;
        for (int r = 0; r < 12; r++) {
            double cMaj = corr(c, MAJ, r), cMin = corr(c, MIN, r);
            if (cMaj > best) { best = cMaj; root = r; minor = 0; }
            if (cMin > best) { best = cMin; root = r; minor = 1; }
        }
        return new int[]{root, minor};
    }

    private static float[] keyBonus(int keyRoot, boolean keyMinor) {
        float[] bonus = new float[NCH];
        int[][] dia = keyMinor
                ? new int[][]{{0, 1}, {3, 0}, {5, 1}, {7, 1}, {7, 0}, {7, 2}, {8, 0}, {10, 0}, {2, 0}}
                : new int[][]{{0, 0}, {2, 1}, {4, 1}, {5, 0}, {7, 0}, {7, 2}, {9, 1}, {10, 0}, {2, 0}};
        float[] amount = keyMinor
                ? new float[]{0.06f, 0.05f, 0.05f, 0.03f, 0.04f, 0.04f, 0.05f, 0.05f, 0.0f}
                : new float[]{0.06f, 0.05f, 0.03f, 0.05f, 0.06f, 0.05f, 0.05f, 0.02f, 0.02f};
        for (int i = 0; i < NCH; i++) bonus[i] = -0.02f;
        for (int i = 0; i < dia.length; i++) bonus[((keyRoot + dia[i][0]) % 12) * QUAL.length + dia[i][1]] = amount[i];
        return bonus;
    }

    private static void viterbi(float[][] score, int from, int to, float scale, float change, int[] label) {
        int len = to - from;
        float[] prev = new float[NCH], cur = new float[NCH];
        int[][] back = new int[len][NCH];
        for (int c = 0; c < NCH; c++) prev[c] = score[from][c] * scale;
        for (int t = 1; t < len; t++) {
            int best = 0;
            for (int c = 1; c < NCH; c++) if (prev[c] > prev[best]) best = c;
            for (int c = 0; c < NCH; c++) {
                float stay = prev[c], jump = prev[best] - change;
                if (stay >= jump) { cur[c] = stay; back[t][c] = c; } else { cur[c] = jump; back[t][c] = best; }
                cur[c] += score[from + t][c] * scale;
            }
            float[] sw = prev; prev = cur; cur = sw;
        }
        int c = 0;
        for (int i = 1; i < NCH; i++) if (prev[i] > prev[c]) c = i;
        for (int t = len - 1; t >= 0; t--) { label[from + t] = c; c = back[t][c]; }
    }

    // ── helpers ──

    static double midiHz(double m) { return 440.0 * Math.pow(2, (m - 69) / 12.0); }

    private static float[][] templates() {
        float[][] t = new float[NCH][12];
        for (int root = 0; root < 12; root++)
            for (int q = 0; q < QUAL.length; q++) {
                float[] v = t[root * QUAL.length + q];
                for (int iv : IV[q]) v[(root + iv) % 12] = iv == 0 ? 1.2f : iv == 10 ? 0.8f : 1f;
                normalize(v);
            }
        return t;
    }

    private static float bestTemplate(float[] chroma) {
        float best = 0;
        for (float[] t : TEMPLATES) best = Math.max(best, dot(chroma, t));
        return best;
    }
    private static final float[][] TEMPLATES = templates();

    private static float maxOff(float[] bass, int root, int[] iv) {
        float m = 0;
        for (int i = 0; i < 12; i++) {
            boolean in = false;
            for (int k : iv) if ((root + k) % 12 == i) in = true;
            if (!in) m = Math.max(m, bass[i]);
        }
        return m;
    }

    private static float dot(float[] a, float[] b) { float s = 0; for (int i = 0; i < 12; i++) s += a[i] * b[i]; return s; }

    private static void normalize(float[] v) {
        double n = 0;
        for (float x : v) n += x * x;
        n = Math.sqrt(n);
        if (n > 0) for (int i = 0; i < v.length; i++) v[i] /= n;
    }

    private static double corr(double[] x, double[] prof, int root) {
        double mx = 0, mp = 0;
        for (int i = 0; i < 12; i++) { mx += x[i]; mp += prof[i]; }
        mx /= 12; mp /= 12;
        double sxy = 0, sxx = 0, syy = 0;
        for (int i = 0; i < 12; i++) {
            double a = x[i] - mx, b = prof[((i - root) % 12 + 12) % 12] - mp;
            sxy += a * b; sxx += a * a; syy += b * b;
        }
        return sxx <= 0 ? -1 : sxy / Math.sqrt(sxx * syy);
    }

    private static float percentile(float[] v, float q) {
        if (v.length == 0) return 0;
        float[] c = v.clone();
        Arrays.sort(c);
        return c[Math.min(c.length - 1, (int) (q * c.length))];
    }

    private static boolean[] detectMusic(float[] db, float[] tonal, float[] spread, float[] chordness, float floorDb, float minTonal) {
        int n = db.length;
        boolean[] m = new boolean[n];
        for (int f = 0; f < n; f++)
            m[f] = db[f] > Math.max(floorDb + 10, -60) && tonal[f] > minTonal && spread[f] >= 2 && chordness[f] > 0.7f;
        m = smoothMask(m, 15, n);      // vote over ~2 s
        fillAndPrune(m, 12, 24);       // fill gaps < 1.5 s, drop music < 3 s
        return m;
    }

    private static boolean[] smoothMask(boolean[] m, int w, int n) {
        boolean[] out = new boolean[n];
        int h = w / 2;
        for (int i = 0; i < n; i++) {
            int on = 0, all = 0;
            for (int j = Math.max(0, i - h); j <= Math.min(n - 1, i + h); j++) { all++; if (m[j]) on++; }
            out[i] = on * 2 > all;
        }
        return out;
    }

    private static void fillAndPrune(boolean[] m, int maxGap, int minRun) {
        int n = m.length;
        for (int i = 0; i < n; i++) {          // fill short gaps between music
            if (m[i]) continue;
            int s = i;
            while (i < n && !m[i]) i++;
            if (s > 0 && i < n && i - s < maxGap) for (int j = s; j < i; j++) m[j] = true;
        }
        for (int i = 0; i < n; i++) {          // drop short music bits
            if (!m[i]) continue;
            int s = i;
            while (i < n && m[i]) i++;
            if (i - s < minRun) for (int j = s; j < i; j++) m[j] = false;
        }
    }
}
