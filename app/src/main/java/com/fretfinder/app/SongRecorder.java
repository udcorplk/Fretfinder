package com.fretfinder.app;

import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.List;

/**
 * Records a song through the microphone (16 kHz mono), keeps the audio for speech-to-text,
 * and names the chord every ~128 ms while it plays.
 */
public class SongRecorder {

    public interface Listener {
        void onLive(long ms, String chord, float level);   // chord may be null
        void onStopped();
    }

    public static final int SR = 16000;
    private static final int N = 8192, HOP = 2048;
    public static final int MAX_SECONDS = 360;

    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile boolean running;
    private String lastRaw;
    private Thread thread;

    private short[] audio = new short[SR * 60];
    private int samples = 0;
    private final List<SongTranscriber.Frame> frames = new ArrayList<SongTranscriber.Frame>();

    private final android.content.Context ctx;

    public SongRecorder(Listener l) { this(null, l); }
    public SongRecorder(android.content.Context c, Listener l) { ctx = c == null ? null : c.getApplicationContext(); listener = l; }

    public boolean isRunning() { return running; }
    public short[] audio() { return audio; }
    public int samples() { return samples; }
    public synchronized List<SongTranscriber.Frame> frames() { return new ArrayList<SongTranscriber.Frame>(frames); }

    public void start() {
        if (running) return;
        samples = 0;
        frames.clear();
        running = true;
        thread = new Thread(new Runnable() { @Override public void run() {
            try { loop(); } catch (Throwable e) { running = false; CrashLog.handled(null, "song-recorder", e); post(null, -1); }
        } }, "song-recorder");
        thread.start();
    }

    public void stop() {
        running = false;
        if (thread != null) { try { thread.join(800); } catch (InterruptedException ignored) {} thread = null; }
    }

    /**
     * The phone's normal microphone setting cleans up the sound for calls (noise suppression, auto volume), which
     * treats held chords as "noise". Use the raw microphone where the phone offers it, else the voice-recognition one
     * (no automatic volume).
     */
    private int source() {
        if (android.os.Build.VERSION.SDK_INT >= 24 && ctx != null) {
            android.media.AudioManager am = (android.media.AudioManager) ctx.getSystemService(android.content.Context.AUDIO_SERVICE);
            String raw = am == null ? null : am.getProperty("android.media.property.SUPPORT_AUDIO_SOURCE_UNPROCESSED");
            if ("true".equals(raw)) return 9;   // MediaRecorder.AudioSource.UNPROCESSED
        }
        return MediaRecorder.AudioSource.VOICE_RECOGNITION;
    }

    private void loop() {
        int minBuf = AudioRecord.getMinBufferSize(SR, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        AudioRecord rec;
        try {
            rec = new AudioRecord(source(), SR, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, Math.max(minBuf, HOP * 8));
        } catch (Exception e) { running = false; post(null, -1); return; }
        if (rec.getState() != AudioRecord.STATE_INITIALIZED) { rec.release(); running = false; post(null, -1); return; }

        ChordDetector det = new ChordDetector(N, SR);
        float[] win = new float[N];
        short[] pcm = new short[HOP];
        rec.startRecording();
        try {
            while (running && samples < SR * MAX_SECONDS) {
                int got = 0;
                while (got < HOP && running) { int r = rec.read(pcm, got, HOP - got); if (r <= 0) break; got += r; }
                if (got < HOP) continue;
                if (samples + HOP > audio.length) audio = java.util.Arrays.copyOf(audio, audio.length * 2);
                System.arraycopy(pcm, 0, audio, samples, HOP);
                samples += HOP;
                System.arraycopy(win, HOP, win, 0, N - HOP);
                double sum = 0;
                for (int i = 0; i < HOP; i++) { float v = pcm[i] / 32768f; win[N - HOP + i] = v; sum += v * v; }
                float level = (float) Math.min(1, Math.sqrt(sum / HOP) * 6);
                long ms = (samples - N / 2) * 1000L / SR;   // centre of the analysis window
                ChordDetector.Result r = samples >= N ? det.detect(win) : null;
                String raw = r == null ? null : r.name;
                String chord = raw != null && raw.equals(lastRaw) ? raw : null;
                lastRaw = raw;
                synchronized (this) { frames.add(new SongTranscriber.Frame(Math.max(0, ms), chord)); }
                final long now = samples * 1000L / SR;
                post(chord, level, now);
            }
        } finally {
            try { rec.stop(); } catch (Exception ignored) {}
            rec.release();
            running = false;
            main.post(new Runnable() { @Override public void run() { listener.onStopped(); } });
        }
    }

    private void post(final String chord, final float level) { post(chord, level, samples * 1000L / SR); }

    private void post(final String chord, final float level, final long ms) {
        main.post(new Runnable() { @Override public void run() { listener.onLive(ms, chord, level); } });
    }
}
