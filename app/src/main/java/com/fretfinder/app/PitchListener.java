package com.fretfinder.app;

import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Looper;

/** Reads the microphone on a background thread and reports stable notes on the UI thread. */
public class PitchListener {

    public interface Callback {
        /** midi = -1 means silence / no clear note. */
        void onNote(int midi, double hz, double cents);
    }

    private static final int SAMPLE_RATE = 44100;
    private static final double MIN_HZ = 60;    // below drop C (65 Hz)
    private static final double MAX_HZ = 1400;  // above high E 24th fret (1319 Hz)
    private static final double RMS_GATE = 0.01;

    private final Callback callback;

    /** Optional: every reading (Hz, or -1), for the tuner's own steadying. */
    public interface RawCallback { void onReading(double hz); }
    private volatile RawCallback raw;
    public void setRawCallback(RawCallback r) { raw = r; }
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile boolean running;
    private Thread thread;

    public PitchListener(Callback callback) {
        this.callback = callback;
    }

    public boolean isRunning() {
        return running;
    }

    public void start() {
        if (running) return;
        running = true;
        thread = new Thread(new Runnable() {
            @Override public void run() {
                try { loop(); } catch (Throwable e) { running = false; CrashLog.handled(null, "pitch-listener", e); }
            }
        }, "pitch-listener");
        thread.start();
    }

    public void stop() {
        running = false;
        if (thread != null) {
            try { thread.join(500); } catch (InterruptedException ignored) {}
            thread = null;
        }
    }

    private void loop() {
        Yin yin = new Yin(SAMPLE_RATE, MIN_HZ, MAX_HZ, 0.15);
        int window = yin.requiredWindow() + 2;
        int minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        AudioRecord rec;
        try {
            // the voice-recognition input skips the call-style noise suppression and auto volume, which bend held notes
            rec = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                    Math.max(minBuf, window * 4));
        } catch (Exception e) {
            running = false;
            return;
        }
        if (rec.getState() != AudioRecord.STATE_INITIALIZED) {
            rec.release();
            running = false;
            return;
        }

        short[] pcm = new short[window / 2];          // hop = half a window
        float[] buf = new float[window];
        int lastMidi = -1, candidate = -1, streak = 0, silentFrames = 0;

        rec.startRecording();
        try {
            while (running) {
                int n = 0;
                while (n < pcm.length && running) {
                    int r = rec.read(pcm, n, pcm.length - n);
                    if (r <= 0) break;
                    n += r;
                }
                if (n < pcm.length) continue;

                // slide window left by hop and append new samples
                int hop = pcm.length;
                System.arraycopy(buf, hop, buf, 0, window - hop);
                double sumSq = 0;
                for (int i = 0; i < hop; i++) {
                    float v = pcm[i] / 32768f;
                    buf[window - hop + i] = v;
                    sumSq += v * v;
                }
                double rms = Math.sqrt(sumSq / hop);

                double hz = rms < RMS_GATE ? -1 : yin.detect(buf, window);
                if (hz > 0 && yin.lastConfidence < 0.72) hz = -1;      // not a clear note (finger noise, room sound)
                if (raw != null) {                                    // the tuner wants every reading, steadied by its own tracker
                    final double h = hz;
                    main.post(new Runnable() { @Override public void run() { try { if (running && raw != null) raw.onReading(h); } catch (RuntimeException e) { CrashLog.handled(null, "showing a reading", e); } } });
                }
                if (hz <= 0) {
                    if (++silentFrames >= 4 && lastMidi != -1) {
                        lastMidi = -1;
                        post(-1, 0, 0);
                    }
                    streak = 0;
                    continue;
                }
                silentFrames = 0;
                double m = Notes.midiFromFrequency(hz);
                int midi = (int) Math.round(m);
                double cents = (m - midi) * 100.0;

                // Require two agreeing frames before changing the note (reduces flicker)
                if (midi == candidate) streak++; else { candidate = midi; streak = 1; }
                if (streak >= 2 || midi == lastMidi) {
                    lastMidi = midi;
                    post(midi, hz, cents);
                }
            }
        } finally {
            try { rec.stop(); } catch (Exception ignored) {}
            rec.release();
        }
    }

    private void post(final int midi, final double hz, final double cents) {
        main.post(new Runnable() {
            @Override public void run() {
                try { if (running) callback.onNote(midi, hz, cents); } catch (RuntimeException e) { CrashLog.handled(null, "showing a note", e); }
            }
        });
    }
}
