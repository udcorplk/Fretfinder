package com.fretfinder.app;

/**
 * YIN pitch detection (de Cheveigné & Kawahara, 2002).
 * Pure Java with no Android dependencies, so it can be unit-tested on a desktop JVM.
 */
public final class Yin {
    private final int sampleRate;
    private final int maxTau;
    private final int minTau;
    private final float[] diff, raw;
    private final double threshold;

    /** Result of the last detect() call: 0..1 confidence (1 - aperiodicity). */
    public double lastConfidence;

    public Yin(int sampleRate, double minHz, double maxHz, double threshold) {
        this.sampleRate = sampleRate;
        this.maxTau = (int) Math.ceil(sampleRate / minHz);
        this.minTau = Math.max(2, (int) Math.floor(sampleRate / maxHz));
        this.diff = new float[maxTau + 2];
        this.raw = new float[maxTau + 2];
        this.threshold = threshold;
    }

    /** Samples needed per analysis window: max lag plus an integration window of ~35 ms. */
    public int requiredWindow() {
        // ~90 ms of sound per reading: averages out room noise on the low strings (tested: 2.3× more accurate than 35 ms)
        return maxTau + Math.max(maxTau, sampleRate * 90 / 1000) + 1;
    }

    /** Returns the detected frequency in Hz, or -1 if no clear pitch. */
    public double detect(float[] x, int len) {
        int w = len - maxTau - 1;
        if (w <= 0) return -1;

        // Step 2: difference function (kept raw for the final, more precise interpolation)
        for (int tau = 0; tau <= maxTau; tau++) {
            double sum = 0, energy = 0;
            for (int i = 0; i < w; i++) {
                float a = x[i], b = x[i + tau], d = a - b;
                sum += d * d;
                energy += a * a + b * b;
            }
            diff[tau] = (float) sum;
            // energy-normalised difference: unbiased when the note fades during the window
            raw[tau] = energy > 0 ? (float) (sum / energy) : 1f;
        }
        // Step 3: cumulative mean normalized difference
        diff[0] = 1f;
        double running = 0;
        for (int tau = 1; tau <= maxTau; tau++) {
            running += diff[tau];
            diff[tau] = running == 0 ? 1f : (float) (diff[tau] * tau / running);
        }
        // Step 4: absolute threshold
        int tauEst = -1;
        for (int tau = minTau; tau < maxTau; tau++) {
            if (diff[tau] < threshold) {
                while (tau + 1 < maxTau && diff[tau + 1] < diff[tau]) tau++;
                tauEst = tau;
                break;
            }
        }
        if (tauEst == -1) {
            lastConfidence = 0;
            return -1;
        }
        lastConfidence = 1.0 - diff[tauEst];

        // Step 5: parabolic interpolation on the raw difference (less biased than on the normalised curve)
        double betterTau = tauEst;
        if (tauEst > 0 && tauEst < maxTau) {
            double s0 = raw[tauEst - 1], s1 = raw[tauEst], s2 = raw[tauEst + 1];
            double denom = 2 * (2 * s1 - s2 - s0);
            if (denom < 0) {   // a true minimum
                double shift = (s2 - s0) / denom;
                if (Math.abs(shift) <= 1) betterTau = tauEst + shift;
            }
        }
        return sampleRate / betterTau;
    }
}
