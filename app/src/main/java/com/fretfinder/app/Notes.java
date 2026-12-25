package com.fretfinder.app;

/** Note-name and pitch helpers. Notes are MIDI numbers (A4 = 69 = 440 Hz). */
public final class Notes {
    private Notes() {}

    public static final String[] SHARPS = {"C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"};
    public static final String[] FLATS  = {"C", "Db", "D", "Eb", "E", "F", "Gb", "G", "Ab", "A", "Bb", "B"};

    /** Standard tuning, low E (string 6) first: E2 A2 D3 G3 B3 E4. */
    public static final int[] STANDARD_TUNING = {40, 45, 50, 55, 59, 64};

    public static int pitchClass(int midi) {
        return ((midi % 12) + 12) % 12;
    }

    public static String name(int midi, boolean flats) {
        return (flats ? FLATS : SHARPS)[pitchClass(midi)];
    }

    public static int octave(int midi) {
        return (midi >= 0 ? midi / 12 : (midi - 11) / 12) - 1; // floorDiv needs API 24
    }

    public static String nameWithOctave(int midi, boolean flats) {
        return name(midi, flats) + octave(midi);
    }

    public static double frequency(int midi) {
        return 440.0 * Math.pow(2.0, (midi - 69) / 12.0);
    }

    /** Fractional MIDI number for a frequency. */
    public static double midiFromFrequency(double hz) {
        return 69.0 + 12.0 * Math.log(hz / 440.0) / Math.log(2.0);
    }
}
