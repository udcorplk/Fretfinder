# Fret Finder

An Android app for finding notes on a guitar fretboard in standard tuning (E A D G B E), frets 0–15.

## Features
- **Tap a fret** to see its note name, octave and frequency, and hear it played.
- **Pick a note** (C … B chips) to highlight every place it appears on the neck.
- **Listen**: play a single note on your guitar. The app detects the pitch through the microphone, shows the note and how many cents sharp or flat it is, and highlights where it is on the neck. Exact-pitch positions show in bright green, and the same note in other octaves shows in dark green.
- Toggle between sharp (♯) and flat (♭) names, and show all note names at once.

## Install the APK
Copy `FretFinder.apk` to your phone and open it. Allow "Install unknown apps" for your file manager or browser if Android asks. Requires Android 6.0 or newer.

## Build from source
**Android Studio:** open this folder, let Gradle sync, and run. The app uses no external libraries.

**Command line (Linux):**
```
sudo apt install aapt apksigner dalvik-exchange android-sdk-platform-23 zipalign openjdk-17-jdk
./build_apk.sh
```
`fretfinder.keystore` (password `android`) is the key that signed the APK. Keep it if you want future builds to install as updates over this one.

## Code
- `MainActivity.java`: UI, modes, and microphone permission
- `FretboardView.java`: draws the neck and handles taps
- `PitchListener.java` + `Yin.java`: microphone capture and YIN pitch detection
- `TonePlayer.java`: synthesized plucked-string sound
- `Notes.java`: note names, tuning, and frequency math
