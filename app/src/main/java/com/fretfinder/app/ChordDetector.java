package com.fretfinder.app;

/**
 * Names a strummed chord from a block of audio: FFT → peaks → 12-note "chroma" profile,
 * compared with chord templates, with a nudge towards the lowest (bass) note as the root.
 * Pure Java (testable off-device).
 */
public final class ChordDetector {

    public static final class Result {
        public final String name;      // e.g. "Am", "G7"
        public final int root;         // pitch class
        public final String quality;   // "", "m", "7", ...
        public final float confidence; // 0..1
        public final float[] chroma;   // normalised 12-note profile
        Result(String n, int r, String q, float c, float[] ch) { name = n; root = r; quality = q; confidence = c; chroma = ch; }
    }

    private static final String[] QUALITIES = {"", "m", "7", "m7", "maj7", "sus2", "sus4", "dim"};
    private static final int[][] INTERVALS = {
            {0, 4, 7}, {0, 3, 7}, {0, 4, 7, 10}, {0, 3, 7, 10}, {0, 4, 7, 11}, {0, 2, 7}, {0, 5, 7}, {0, 3, 6}};
    private static final float[] PRIOR = {0.02f, 0.02f, -0.01f, -0.005f, -0.03f, -0.045f, -0.045f, -0.06f};

    private final int n, sampleRate;
    private final float[] window, re, im;

    public ChordDetector(int fftSize, int sampleRate) {
        this.n = fftSize;
        this.sampleRate = sampleRate;
        window = new float[n];
        for (int i = 0; i < n; i++) window[i] = (float) (0.5 - 0.5 * Math.cos(2 * Math.PI * i / (n - 1)));
        re = new float[n];
        im = new float[n];
    }

    public int size() { return n; }

    /** x must hold at least fftSize samples (-1..1). Returns null for silence or no clear chord. */
    public Result detect(float[] x) {
        double energy = 0;
        for (int i = 0; i < n; i++) { re[i] = x[i] * window[i]; im[i] = 0; energy += x[i] * x[i]; }
        if (Math.sqrt(energy / n) < 0.008) return null;
        fft(re, im);

        int lo = (int) (62.0 * n / sampleRate), hi = Math.min(n / 2 - 2, (int) (2100.0 * n / sampleRate));
        float[] mag = new float[hi + 2];
        float max = 0;
        for (int k = lo - 1; k <= hi + 1; k++) {
            mag[k] = (float) Math.sqrt(re[k] * re[k] + im[k] * im[k]);
            if (k >= lo && k <= hi) max = Math.max(max, mag[k]);
        }
        if (max <= 0) return null;

        float[] chroma = new float[12];
        int bassPc = -1;
        float bassFloor = 0;
        for (int k = lo; k <= hi; k++) if (k * (float) sampleRate / n < 260) bassFloor = Math.max(bassFloor, mag[k]);
        for (int k = lo; k <= hi; k++) {
            float m = mag[k];
            if (m < max * 0.04f || m < mag[k - 1] || m < mag[k + 1]) continue;   // local peaks only
            // refine the peak frequency (parabolic)
            float a = mag[k - 1], b = m, c = mag[k + 1];
            float den = a - 2 * b + c;
            float off = den != 0 ? 0.5f * (a - c) / den : 0;
            double f = (k + off) * sampleRate / (double) n;
            double midi = 69 + 12 * Math.log(f / 440.0) / Math.log(2);
            long nearest = Math.round(midi);
            double dev = Math.abs(midi - nearest);
            if (dev > 0.4) continue;
            int pc = (int) (((nearest % 12) + 12) % 12);
            // lower notes count a little more (fewer harmonics up there are fundamentals)
            float w = (float) Math.sqrt(m) * (float) (1 - dev / 0.5) * (f < 400 ? 1.2f : f < 900 ? 1f : 0.7f);
            chroma[pc] += w;
            if (bassPc < 0 && f < 260 && m > bassFloor * 0.3f) bassPc = pc;
        }
        float norm = 0;
        for (float v : chroma) norm += v * v;
        norm = (float) Math.sqrt(norm);
        if (norm <= 0) return null;
        for (int i = 0; i < 12; i++) chroma[i] /= norm;

        float best = -1;
        int bestRoot = 0, bestQ = 0;
        for (int root = 0; root < 12; root++) {
            for (int q = 0; q < QUALITIES.length; q++) {
                float[] t = new float[12];
                for (int iv : INTERVALS[q]) t[(root + iv) % 12] = iv == 0 ? 1.25f : 1f;
                float tn = 0, dot = 0;
                for (int i = 0; i < 12; i++) { tn += t[i] * t[i]; dot += t[i] * chroma[i]; }
                float score = dot / (float) Math.sqrt(tn) + PRIOR[q];
                if (bassPc == root) score += 0.08f;
                else if (bassPc >= 0 && t[bassPc] > 0) score += 0.02f;
                if (score > best) { best = score; bestRoot = root; bestQ = q; }
            }
        }
        if (best < 0.62f) return null;
        String name = Notes.SHARPS[bestRoot] + QUALITIES[bestQ];
        return new Result(name, bestRoot, QUALITIES[bestQ], Math.min(1f, best), chroma);
    }

    /** In-place iterative radix-2 FFT. */
    static void fft(float[] re, float[] im) {
        int n = re.length;
        for (int i = 1, j = 0; i < n; i++) {
            int bit = n >> 1;
            for (; (j & bit) != 0; bit >>= 1) j ^= bit;
            j ^= bit;
            if (i < j) {
                float t = re[i]; re[i] = re[j]; re[j] = t;
                t = im[i]; im[i] = im[j]; im[j] = t;
            }
        }
        for (int len = 2; len <= n; len <<= 1) {
            double ang = -2 * Math.PI / len;
            float wr = (float) Math.cos(ang), wi = (float) Math.sin(ang);
            for (int i = 0; i < n; i += len) {
                float cr = 1, ci = 0;
                for (int k = 0; k < len / 2; k++) {
                    int a = i + k, b = a + len / 2;
                    float xr = re[b] * cr - im[b] * ci, xi = re[b] * ci + im[b] * cr;
                    re[b] = re[a] - xr; im[b] = im[a] - xi;
                    re[a] += xr; im[a] += xi;
                    float t = cr * wr - ci * wi;
                    ci = cr * wi + ci * wr;
                    cr = t;
                }
            }
        }
    }
}
