# UDCORP FretFinder — web app (iPhone, Android, laptop)

FretFinder in the browser. On an iPhone it installs to the Home Screen and then works like an app, offline too.

## What's in it

- **Songs**: chords over the words, key change, capo with the easiest shapes, auto-scroll (speed or song length), play-along with next-chord diagrams, section buttons, ×2 repeats, Sinhala letters for Singlish lyrics (learns your fixes), "as typed" view
- **Add songs**: paste or type, text and ChordPro files, Word files, whole Word chord books (one song per heading), shared song and setlist files, **scan** a photo or PDF of a song sheet (camera or Files)
- **Listen & write**: play a song near the phone (or open an audio file) and get its chords and key; with a Google key, the words too
- **Setlists**: order songs, stage mode, Bluetooth page-turner pedal or keyboard turns the page
- **Tuner**: strobe and tape meters, 7 tunings, reference pitch
- **Fretboard**: every place a note lives, tap to hear, listen through the mic
- **Practice**: scales and arpeggios note by note (auto-play, live tempo), note quiz, chord finder, one-minute chord changes
- **Backups**: the same file as the Android app, in both directions
- English and Sinhala menus

## Put it online with GitHub Pages (free)

1. Sign in at github.com (create a free account if needed).
2. Click **+ › New repository**. Name it `fretfinder`, choose **Public**, click **Create repository**.
3. On the new repository's page click **uploading an existing file**. Drag in **everything inside this folder** (index.html, manifest.webmanifest, sw.js, README.md and the css, fonts, icons and js folders). Click **Commit changes**.
4. Open **Settings › Pages**. Under **Build and deployment**, set Source to **Deploy from a branch**, Branch to **main** and folder **/ (root)**. Click **Save**.
5. After a minute or two the page shows your link: `https://YOUR-USER-NAME.github.io/fretfinder/`. Send that link to iPhone users.

## Scanning and words: the Google Cloud key

Chords from Listen & write work offline. Scanning and the words need Google Cloud, with a key each person enters in **Settings › Google Cloud key** (kept on that phone only).

The Android app's key won't work here, because it's restricted to the Android app. Make a second key for the website:

1. Google Cloud › APIs & Services › Credentials › **Create credentials › API key**.
2. **Application restrictions: Websites**. Add `https://YOUR-USER-NAME.github.io/fretfinder/*`.
3. **API restrictions**: Cloud Vision API and Cloud Speech-to-Text API.
4. Copy the key and paste it in the app.

## Installing on an iPhone

Open the link in **Safari** › tap **Share** › **Add to Home Screen** › **Add**. FretFinder then opens from its icon, full screen, and works without internet.

Songs are saved on each phone. Use **Settings › Back up now** to save a backup file to Files or iCloud Drive.

## Updating

Upload the changed files to the same repository. Change `VERSION` in `sw.js` each time, so phones fetch the new version.

## Privacy

No accounts, no ads, no tracking. Songs and settings stay in the phone's browser storage. The microphone is used only while the tuner, Fretboard Listen or Listen & write is on. Photos and PDFs you scan, and the music parts of a Listen & write recording when words are wanted, go straight from the phone to Google Cloud to be read, and only then.

Questions: udcorplk@gmail.com

Fonts: Bricolage Grotesque and Atkinson Hyperlegible, SIL Open Font License (licences in `fonts/`).
