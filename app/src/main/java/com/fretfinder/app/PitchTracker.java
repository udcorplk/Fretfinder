package com.fretfinder.app;

import java.util.Arrays;

/**
 * Turns raw pitch readings into a steady, accurate tuner reading:
 *  - ignores readings the detector isn't confident about (finger noise, room sound);
 *  - folds octave mistakes (a low E read as E3) back to the string being tuned;
 *  - takes the median of the last few readings, so single stray readings never move the pointer;
 *  - smooths more as the note settles (steady and precise), but jumps at once to a clearly new note;
 *  - holds the last reading briefly through short gaps, then reports silence.
 * Pure Java (testable off-device).
 */
public final class PitchTracker {
    private static final int MEDIAN = 5, MISSES_TO_SILENCE = 7;
    private static final double MIN_CONFIDENCE = 0.72;

    private final double[] recent = new double[MEDIAN];   // log2(Hz)
    private int count, next, misses, settled;
    private double smooth = Double.NaN;                     // log2(Hz)

    public void reset() { count = 0; next = 0; misses = 0; settled = 0; smooth = Double.NaN; }

    /**
     * @param hz raw reading (≤ 0 when nothing was detected)
     * @param confidence detector confidence 0…1
     * @param target frequency of the string being tuned, or ≤ 0 if unknown
     * @return the steady reading in Hz, or -1 for silence
     */
    public double feed(double hz, double confidence, double target) {
        if (hz <= 0 || confidence < MIN_CONFIDENCE) {
            if (++misses >= MISSES_TO_SILENCE) { reset(); return -1; }
            return Double.isNaN(smooth) ? -1 : Math.pow(2, smooth);
        }
        misses = 0;
        double l = log2(hz);
        if (target > 0) {                       // octave mistakes: within ±40 cents of 2× or ½× the string
            double lt = log2(target);
            for (int k = -2; k <= 2; k++) {
                if (k == 0) continue;
                if (Math.abs(l - k - lt) < 40 / 1200.0) { l -= k; break; }
            }
        }
        recent[next] = l;
        next = (next + 1) % MEDIAN;
        if (count < MEDIAN) count++;
        double[] w = Arrays.copyOf(recent, count);
        Arrays.sort(w);
        double med = w[count / 2];

        if (Double.isNaN(smooth) || Math.abs(med - smooth) * 1200 > 35) { smooth = med; settled = 0; }   // a new note: jump
        else {
            double diffCents = Math.abs(med - smooth) * 1200;
            double alpha = diffCents < 2 ? 0.12 : diffCents < 8 ? 0.22 : 0.4;            // calmer as it settles
            alpha = Math.max(alpha, 1.0 / (++settled + 1));                                 // plain average at first: no lag
            smooth += alpha * (med - smooth);
        }
        return Math.pow(2, smooth);
    }

    private static double log2(double v) { return Math.log(v) / Math.log(2); }
}
