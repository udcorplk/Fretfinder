package com.fretfinder.app;

import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;

import java.util.Random;

/** Plays a short plucked-string sound (Karplus-Strong) for a MIDI note. */
public class TonePlayer {
    private static final int SR = 44100;
    private AudioTrack current;

    public synchronized void play(int midi) { playHz(Notes.frequency(midi)); }

    public synchronized void playHz(double hz) {
        stop();
        int n = (int) (SR * 1.4);
        short[] out = synth(hz, n);
        AudioTrack t = track(SR, n * 2, AudioTrack.MODE_STATIC);
        t.write(out, 0, n);
        t.play();
        current = t;
    }

    static AudioTrack track(int sr, int bytes, int mode) {
        return new AudioTrack(new android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC).build(),
                new AudioFormat.Builder().setSampleRate(sr).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build(),
                bytes, mode, android.media.AudioManager.AUDIO_SESSION_ID_GENERATE);
    }

    public synchronized void stop() {
        if (current != null) {
            try { current.stop(); } catch (Exception ignored) {}
            current.release();
            current = null;
        }
    }

    private static short[] synth(double hz, int n) {
        int period = Math.max(2, (int) Math.round(SR / hz));
        float[] ring = new float[period];
        Random rnd = new Random(7);
        for (int i = 0; i < period; i++) ring[i] = rnd.nextFloat() * 2f - 1f;
        short[] out = new short[n];
        int idx = 0;
        float decay = 0.996f;
        for (int i = 0; i < n; i++) {
            int next = (idx + 1) % period;
            float v = ring[idx];
            ring[idx] = decay * 0.5f * (ring[idx] + ring[next]);
            idx = next;
            float env = i > n - 2000 ? (n - i) / 2000f : 1f; // fade out to avoid a click
            out[i] = (short) (v * env * 0.6f * 32767);
        }
        return out;
    }
}
