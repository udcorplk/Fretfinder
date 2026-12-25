package com.fretfinder.app;

import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Looper;

/** Listens to the microphone and reports the chord being played (steadied over two readings). */
public class ChordListener {

    public interface Callback { void onChord(ChordDetector.Result r); }   // r == null → silence / unclear

    private static final int SR = 44100, N = 16384, HOP = 4096;
    private final Callback cb;
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile boolean running;
    private Thread thread;

    public ChordListener(Callback cb) { this.cb = cb; }

    public boolean isRunning() { return running; }

    public void start() {
        if (running) return;
        running = true;
        thread = new Thread(new Runnable() { @Override public void run() {
            try { loop(); } catch (Throwable e) { running = false; CrashLog.handled(null, "chord-listener", e); }
        } }, "chord-listener");
        thread.start();
    }

    public void stop() {
        running = false;
        if (thread != null) { try { thread.join(500); } catch (InterruptedException ignored) {} thread = null; }
    }

    private void loop() {
        int minBuf = AudioRecord.getMinBufferSize(SR, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        AudioRecord rec;
        try {
            rec = new AudioRecord(MediaRecorder.AudioSource.MIC, SR, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, Math.max(minBuf, HOP * 4));
        } catch (Exception e) { running = false; return; }
        if (rec.getState() != AudioRecord.STATE_INITIALIZED) { rec.release(); running = false; return; }

        ChordDetector det = new ChordDetector(N, SR);
        float[] buf = new float[N];
        short[] pcm = new short[HOP];
        String last = null, candidate = null;
        int silent = 0;
        rec.startRecording();
        try {
            while (running) {
                int got = 0;
                while (got < HOP && running) { int r = rec.read(pcm, got, HOP - got); if (r <= 0) break; got += r; }
                if (got < HOP) continue;
                System.arraycopy(buf, HOP, buf, 0, N - HOP);
                for (int i = 0; i < HOP; i++) buf[N - HOP + i] = pcm[i] / 32768f;
                final ChordDetector.Result r = det.detect(buf);
                if (r == null) {
                    if (++silent == 6 && last != null) { last = null; post(null); }
                    candidate = null;
                    continue;
                }
                silent = 0;
                if (r.name.equals(candidate) || r.name.equals(last)) { last = r.name; post(r); }
                candidate = r.name;
            }
        } finally {
            try { rec.stop(); } catch (Exception ignored) {}
            rec.release();
        }
    }

    private void post(final ChordDetector.Result r) {
        main.post(new Runnable() { @Override public void run() { try { if (running) cb.onChord(r); } catch (RuntimeException e) { CrashLog.handled(null, "showing a chord", e); } } });
    }
}
