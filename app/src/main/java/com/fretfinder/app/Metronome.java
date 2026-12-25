package com.fretfinder.app;

import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.Looper;

/**
 * Sample-accurate metronome: writes clicks into a streaming AudioTrack so the beat never drifts.
 * The first beat of each bar is accented. A callback fires on (about) every beat for a visual flash.
 */
public class Metronome {

    public interface BeatListener { void onBeat(int beatInBar); }

    private static final int SR = 44100;
    private volatile int bpm = 90, beatsPerBar = 4;
    private volatile boolean running;
    private Thread thread;
    private BeatListener listener;
    private final Handler main = new Handler(Looper.getMainLooper());

    public void setBpm(int b) { bpm = Math.max(30, Math.min(260, b)); }
    public int bpm() { return bpm; }
    public void setBeatsPerBar(int b) { beatsPerBar = Math.max(1, Math.min(12, b)); }
    public int beatsPerBar() { return beatsPerBar; }
    public void setListener(BeatListener l) { listener = l; }
    public boolean isRunning() { return running; }

    public void start() {
        if (running) return;
        running = true;
        thread = new Thread(new Runnable() { @Override public void run() {
            try { loop(); } catch (Throwable e) { running = false; CrashLog.handled(null, "metronome", e); }
        } }, "metronome");
        thread.setPriority(Thread.MAX_PRIORITY);
        thread.start();
    }

    public void stop() {
        running = false;
        if (thread != null) { try { thread.join(400); } catch (InterruptedException ignored) {} thread = null; }
    }

    private static short[] click(double hz, int ms, float vol) {
        int n = SR * ms / 1000;
        short[] s = new short[n];
        for (int i = 0; i < n; i++) {
            double env = Math.exp(-i / (SR * 0.012));
            s[i] = (short) (Math.sin(2 * Math.PI * hz * i / SR) * env * vol * 32767);
        }
        return s;
    }

    private void loop() {
        short[] hi = click(1760, 40, 0.9f), lo = click(1100, 35, 0.6f);
        int minBuf = AudioTrack.getMinBufferSize(SR, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
        AudioTrack t = TonePlayer.track(SR, Math.max(minBuf, SR / 10), AudioTrack.MODE_STREAM);
        t.play();
        short[] beat = new short[SR * 2];
        int beatIndex = 0;
        try {
            while (running) {
                int len = (int) Math.round(SR * 60.0 / bpm);
                if (beat.length < len) beat = new short[len];
                java.util.Arrays.fill(beat, 0, len, (short) 0);
                final int inBar = beatIndex % beatsPerBar;
                short[] c = inBar == 0 ? hi : lo;
                System.arraycopy(c, 0, beat, 0, Math.min(c.length, len));
                if (listener != null) main.post(new Runnable() { @Override public void run() { try { if (running && listener != null) listener.onBeat(inBar); } catch (RuntimeException e) { CrashLog.handled(null, "beat flash", e); } } });
                int off = 0;
                while (off < len && running) { int w = t.write(beat, off, Math.min(2048, len - off)); if (w <= 0) break; off += w; }
                beatIndex++;
            }
        } finally {
            try { t.pause(); t.flush(); t.stop(); } catch (Exception ignored) {}
            t.release();
        }
    }

    /** Tap tempo: average of the recent taps (resets after a 2 s pause). */
    public static final class Tapper {
        private final long[] taps = new long[6];
        private int count;
        public int tap(long nowMs) {
            if (count > 0 && nowMs - taps[(count - 1) % taps.length] > 2000) count = 0;
            taps[count % taps.length] = nowMs;
            count++;
            int k = Math.min(count, taps.length);
            if (k < 2) return -1;
            long first = taps[(count - k) % taps.length], last = taps[(count - 1) % taps.length];
            return (int) Math.round(60000.0 * (k - 1) / (last - first));
        }
    }
}
