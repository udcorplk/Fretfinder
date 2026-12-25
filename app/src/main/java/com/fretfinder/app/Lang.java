package com.fretfinder.app;

import android.content.Context;

import java.util.HashMap;
import java.util.Map;

/**
 * App language: English or Sinhala. Screens pass their English text through t();
 * when Sinhala is chosen the translation below is shown (English if a line has none yet).
 * To improve a translation, edit the line here — the English text on the left is the key.
 */
public final class Lang {
    private Lang() {}

    private static boolean si;
    private static boolean loaded;
    private static final Map<String, String> SI = new HashMap<String, String>();

    private static void p(String en, String sin) { SI.put(en, sin); }

    static {
        // ── Main screen ──
        p("Listen", "සවන් දෙන්න");
        p("●  Listen", "●  සවන් දෙන්න");
        p("■  Stop", "■  නවත්වන්න");
        p("Stop", "නවත්වන්න");
        p("♪  Songs", "♪  ගීත");
        p("Songs", "ගීත");
        p("Tuner", "ටියුනරය");
        p("Practice", "පුහුණුව");
        p("More", "තවත්");
        p("Tap a fret, pick a note, or press Listen", "ෆ්‍රෙට් එකක් ඔබන්න, ස්වරයක් තෝරන්න, නැත්නම් සවන් දෙන්න ඔබන්න");
        p("Tapped", "ඔබපු ස්ථානය");
        p("Highlight", "සියලු ස්ථාන");
        p("Listening — play one note", "සවන් දෙමින් — එක් ස්වරයක් වාදනය කරන්න");
        p("Sharps or flats", "ෂාප් හෝ ෆ්ලැට්");
        p("Show all note names", "සියලු ස්වර නම් පෙන්වන්න");
        p("Language", "භාෂාව");
        p("Microphone permission is needed to listen", "සවන් දීමට මයික්‍රෆෝන අවසරය අවශ්‍යයි");

        // ── Navigation, settings, layout ──
        p("Fretboard", "ෆ්‍රෙට්බෝඩ්");
        p("Settings", "සැකසුම්");
        p("Note names", "ස්වර නම්");
        p("How sharp and flat notes are written", "ෂාප් සහ ෆ්ලැට් ස්වර ලියන ආකාරය");
        p("Buttons and labels", "බොත්තම් සහ ලේබල");
        p("Forward pedal moves", "ඉදිරි පැඩලය ගෙන යන්නේ");
        p("Bluetooth page-turner pedals work automatically once paired", "බ්ලූටූත් පැඩල සම්බන්ධ කළ පසු ස්වයංක්‍රීයව ක්‍රියා කරයි");
        p("Screen", "තිරයක්");
        p("Section", "කොටසක්");
        p("Volume buttons turn pages", "හඬ බොත්තම්වලින් පිටු මාරු කරන්න");
        p("Only on the song screen", "ගීත තිරයේ පමණි");
        p("Fretboard, tuner, chords, songs and practice", "ෆ්‍රෙට්බෝඩ්, ටියුනරය, කෝඩ්ස්, ගීත සහ පුහුණුව");
        p("Showing all note names", "සියලු ස්වර නම් පෙන්වයි");
        p("Note names hidden", "ස්වර නම් සඟවා ඇත");
        p("Key", "ස්වරය");
        p("Auto-scroll speed", "ස්වයං අනුචලන වේගය");
        p("left", "ඉතිරි");
        p("Edit song", "ගීතය සංස්කරණය");
        p("Add to a setlist", "ලැයිස්තුවකට එක් කරන්න");
        p("Chord layout", "කෝඩ් පිරිසැලසුම");
        p("Wrap fits the screen. As typed keeps your spacing.", "ගළපන්න: තිරයට ගැළපේ. ටයිප් කළ ලෙසම: ඔබේ හිස්තැන් රැකේ.");
        p("Wrap", "ගළපන්න");
        p("Pedal and other settings", "පැඩලය සහ අනෙකුත් සැකසුම්");
        p("Delete song", "ගීතය මකන්න");
        p("original key", "මුල් ස්වරය");
        p("play the shapes shown", "පෙන්වන හැඩ වාදනය කරන්න");
        p("sounds in", "නාදය");
        p("Upload", "උඩුගත කරන්න");
        p("Scan", "ස්කෑන්");

        // ── Home + Listen & write ──
        p("Home", "මුල් පිටුව");
        p("Explore", "ගවේෂණය");
        p("Continue playing", "දිගටම වාදනය කරන්න");
        p("Find any note on the neck", "ගිටාරයේ ඕනෑම ස්වරයක් සොයන්න");
        p("Chords, lyrics and tabs", "කෝඩ්ස්, පද සහ ටැබ්ස්");
        p("Listen & write", "අසා ලියන්න");
        p("Turn a song into a chord sheet", "ගීතයක් කෝඩ් පත්‍රයක් බවට පත් කරන්න");
        p("Get every string in tune", "සෑම තතක්ම සුසර කරන්න");
        p("Note quiz, chord changes, chord finder", "ස්වර ප්‍රශ්නාවලිය, කෝඩ් මාරු, කෝඩ් හඳුනාගැනීම");
        p("Plan a performance", "වාදනයක් සැලසුම් කරන්න");
        p("Your songs", "ඔබේ ගීත");
        p("See all  ›", "සියල්ල  ›");
        p("Good morning", "සුබ උදෑසනක්");
        p("Good afternoon", "සුබ දහවලක්");
        p("Good evening", "සුබ සන්ධ්‍යාවක්");
        p("What shall we play?", "අද මොනවද වාදනය කරන්නේ?");
        p("Words", "පද");
        p("Language the song is sung in", "ගීතය ගායනා කරන භාෂාව");
        p("Chords only", "කෝඩ් පමණයි");
        p("Ready", "සූදානම්");
        p("Chords so far", "මෙතෙක් කෝඩ්ස්");
        p("Start listening", "සවන් දීම අරඹන්න");
        p("Stop and write the sheet", "නවතා පත්‍රය ලියන්න");
        p("Listening… play the song", "සවන් දෙමින්… ගීතය වාදනය කරන්න");
        p("Writing the words…", "පද ලියමින්…");
        p("Check and save", "පරීක්ෂා කර සුරකින්න");
        p("New song", "නව ගීතය");
        p("Use chords only", "කෝඩ් පමණක් භාවිත කරන්න");
        p("Couldn't write the words", "පද ලිවීමට නොහැකි විය");
        p("Open Google Cloud", "Google Cloud විවෘත කරන්න");
        p("Google Cloud key", "Google Cloud යතුර");
        p("Save key", "යතුර සුරකින්න");
        p("Fix any words or chords, add a title, then Save to keep it in your library.", "වැරදි පද හෝ කෝඩ්ස් නිවැරදි කර, මාතෘකාවක් දී, පුස්තකාලයේ තබා ගැනීමට සුරකින්න.");

        p("Import chord book", "කෝඩ් පොත ආයාත කරන්න");
        p("Import all", "සියල්ල ආයාත කරන්න");
        p("Import + setlist per artist", "ආයාත + ගායකයාට ලැයිස්තුවක්");
        p("Open as one song", "එක් ගීතයක් ලෙස විවෘත කරන්න");
        p("Other songs", "වෙනත් ගීත");

        p("Finding the chords…", "කෝඩ් සොයමින්…");
        p("No music heard", "සංගීතයක් ඇසුණේ නැත");
        p("I could only hear talking or noise. Hold the phone 30 cm to 1 m from the speaker or guitar, with the song at a normal volume, and try again.", "කතා කිරීම හෝ ශබ්දය පමණක් ඇසුණා. දුරකථනය ස්පීකරයට හෝ ගිටාරයට සෙ.මී. 30 සිට මීටර් 1ක් දුරින් තබා, සාමාන්‍ය හඬින් ගීතය වාදනය කර නැවත උත්සාහ කරන්න.");
        p("OK", "හරි");
        p("Convert", "පරිවර්තනය");
        p("Now in Sinhala letters. Fix any word, then Save. FretFinder remembers your fixes.", "දැන් සිංහල අකුරින්. ඕනෑම වචනයක් නිවැරදි කර සුරකින්න. ඔබේ නිවැරදි කිරීම් FretFinder මතක තබා ගනී.");
        p("The words are in English letters. Convert them to Sinhala letters?", "පද ඉංග්‍රීසි අකුරින් ඇත. සිංහල අකුරට පරිවර්තනය කරන්නද?");
        p("Saved. Your word fixes will be used in other songs too.", "සුරැකුණා. ඔබේ වචන නිවැරදි කිරීම් අනෙක් ගීතවලත් භාවිත වේ.");
        p("Edit in Sinhala letters", "සිංහල අකුරින් සංස්කරණය");
        p("Search songs or artists", "ගීත හෝ ගායකයන් සොයන්න");
        p("All songs", "සියලු ගීත");
        p("Picked", "තෝරාගත්");
        p("No songs picked yet", "තවම ගීත තෝරා නැත");
        p("song picked", "ගීතයක් තෝරා ඇත");
        p("songs picked", "ගීත තෝරා ඇත");
        p("No songs match", "ගැළපෙන ගීත නැත");
        p("Songs in", "ගීත:");
        p("Choose songs", "ගීත තෝරන්න");
        p("added", "එක් කළා");
        p("New setlist…", "නව ලැයිස්තුවක්…");
        p("Rename", "නම වෙනස් කරන්න");
        p("Delete setlist", "ලැයිස්තුව මකන්න");
        p("song", "ගීතය");
        p("songs", "ගීත");
        p("Done", "හරි");
        p("through", "ක් වාදනය කළා");
        p("Played to the end", "අවසානය දක්වා වාදනය කළා");
        p("GET STARTED", "ආරම්භ කරන්න");
        p("Add your first song", "ඔබේ පළමු ගීතය එක් කරන්න");
        p("Paste, upload, scan or listen", "අලවන්න, උඩුගත කරන්න, ස්කෑන් කරන්න හෝ අසන්න");
        p("artist", "ගායකයා");
        p("artists", "ගායකයන්");
        p("setlist", "ලැයිස්තුව");
        p("setlists", "ලැයිස්තු");
        p("Standard and more", "සම්මත සහ තවත්");
        p("Song to chord sheet", "ගීතයෙන් කෝඩ් පත්‍රයක්");
        p("Find any note", "ඕනෑම ස්වරයක් සොයන්න");
        p("Best streak", "හොඳම අනුපිළිවෙල");
        p("Notes and chords", "ස්වර සහ කෝඩ්");
        p("YOUR SONGS", "ඔබේ ගීත");
        p("RECENT", "මෑතදී");
        p("See all", "සියල්ල බලන්න");
        p("Score", "ලකුණු");
        p("Streak", "අනුපිළිවෙල");
        p("Best", "හොඳම");
        p("CHANGES", "මාරු");
        p("Tune up", "සුසර කරන්න");
        p("Song → chords", "ගීතය → කෝඩ්");
        p("LAST FEW SECONDS", "පසුගිය තත්පර කිහිපය");
        p("REFERENCE PITCH", "යොමු තාරතාව");
        p("Tighten ↑  (too low)", "තද කරන්න ↑  (අඩුයි)");
        p("Loosen ↓  (too high)", "බුරුල් කරන්න ↓  (වැඩියි)");
        p("Holding still: in tune", "නිශ්චලයි: සුසරයි");
        p("Turning back: flat", "ආපසු කැරකෙයි: අඩුයි");
        p("Turning forward: sharp", "ඉදිරියට කැරකෙයි: වැඩියි");
        p("Tape", "පටිය");
        p("Strobe", "ස්ට්‍රෝබ්");
        p("Couldn't save the last backup. Choose the file again.", "අවසන් උපස්ථය සුරැකිය නොහැකි විය. ගොනුව නැවත තෝරන්න.");
        p("Saving…", "සුරකිමින්…");
        p("just now", "දැන්");
        p("min ago", "මිනිත්තු කට පෙර");
        p("h ago", "පැය කට පෙර");
        p("days ago", "දින කට පෙර");
        p("Last saved", "අවසන් වරට සුරැකුණේ");
        p(", with each song's key, capo and speed, and your Sinhala word fixes.", ", එක් එක් ගීතයේ කී, කැපෝ, වේගය සහ ඔබේ සිංහල වචන නිවැරදි කිරීම් සමඟ.");
        p("Automatic backup", "ස්වයංක්‍රීය උපස්ථය");
        p("Keeps a backup file up to date by itself. Put it in Google Drive to be safe if you lose your phone.", "උපස්ථ ගොනුවක් ස්වයංක්‍රීයව යාවත්කාලීනව තබයි. දුරකථනය නැති වුවත් ආරක්ෂිත වීමට එය Google Drive හි තබන්න.");
        p("Automatic backup is off", "ස්වයංක්‍රීය උපස්ථය අක්‍රියයි");
        p("Automatic backup is on", "ස්වයංක්‍රීය උපස්ථය ක්‍රියාත්මකයි");
        p("Back up now to a new file", "දැන් නව ගොනුවකට උපස්ථ කරන්න");
        p("Restore from a backup file", "උපස්ථ ගොනුවකින් ප්‍රතිසාධනය කරන්න");
        p("Android also backs up FretFinder to your Google account, if backup is on in your phone's settings.", "ඔබේ දුරකථන සැකසුම්වල උපස්ථය ක්‍රියාත්මක නම්, Android ද FretFinder ඔබේ Google ගිණුමට උපස්ථ කරයි.");
        p("Back up and restore", "උපස්ථ සහ ප්‍රතිසාධනය");
        p("Skip", "මඟ හරින්න");
        p("Get started", "ආරම්භ කරන්න");
        p("Next", "ඊළඟ");
        p("Find every note", "සෑම ස්වරයක්ම සොයන්න");
        p("Songs with chords", "කෝඩ් සහිත ගීත");
        p("Listen and write", "අසා ලියන්න");
        p("Tune and practise", "සුසර කර පුහුණු වන්න");
        p("Tap a fret or play a note, and FretFinder shows every place it lives on the neck.", "ෆ්‍රෙට් එකක් ඔබන්න හෝ ස්වරයක් වාදනය කරන්න; එය ගිටාරයේ ඇති සෑම තැනක්ම FretFinder පෙන්වයි.");
        p("Sinhala and English songs with chords over the right words. Change key, add a capo, auto-scroll and play along.", "නිවැරදි වචන මත කෝඩ් සහිත සිංහල සහ ඉංග්‍රීසි ගීත. කී වෙනස් කරන්න, කැපෝ එක් කරන්න, ස්වයංක්‍රීයව අනුචලනය කර එක්ව වාදනය කරන්න.");
        p("Play a song near your phone and get its chords and words written down for you.", "දුරකථනය අසල ගීතයක් වාදනය කරන්න; එහි කෝඩ් සහ පද ඔබ වෙනුවෙන් ලියා දෙයි.");
        p("A precise strobe tuner, and quick games for notes and chord changes. A few minutes a day adds up.", "නිවැරදි ස්ට්‍රෝබ් සුසරකයක් සහ ස්වර හා කෝඩ් මාරු සඳහා කෙටි ක්‍රීඩා. දිනකට මිනිත්තු කිහිපයක් ප්‍රමාණවත්.");
        p("NOW", "දැන්");
        p("NEXT", "ඊළඟ");
        p("Play-along", "එක්ව වාදනය");
        p("While scrolling, highlight the line and show the chord now and next", "අනුචලනය වන විට පේළිය උද්දීපනය කර දැන් සහ ඊළඟ කෝඩ් පෙන්වයි");
        p("Share", "බෙදාගන්න");
        p("This song is too long for a QR code. Send it as a file instead.", "මෙම ගීතය QR කේතයකට දිග වැඩියි. ගොනුවක් ලෙස යවන්න.");
        p("Scan with any phone camera or Google Lens, then share the text to FretFinder.", "ඕනෑම දුරකථන කැමරාවකින් හෝ Google Lens මඟින් ස්කෑන් කර, පෙළ FretFinder වෙත බෙදාගන්න.");
        p("Copied. Paste it into any chat.", "පිටපත් කළා. ඕනෑම චැට් එකකට අලවන්න.");
        p("Send to someone", "කෙනෙකුට යවන්න");
        p("Show QR code", "QR කේතය පෙන්වන්න");
        p("Copy as text", "පෙළ ලෙස පිටපත් කරන්න");
        p("Friends with FretFinder get the song exactly, with your key, capo and speed.", "FretFinder ඇති මිතුරන්ට ඔබේ කී, කැපෝ සහ වේගය සමඟ ගීතය නිවැරදිවම ලැබේ.");
        p("Share song", "ගීතය බෙදාගන්න");
        p("Share setlist", "ලැයිස්තුව බෙදාගන්න");
        p("Add some songs to the setlist first", "පළමුව ලැයිස්තුවට ගීත කිහිපයක් එක් කරන්න");
        p("Added", "එක් කළා");
        p("Shared setlist", "බෙදාගත් ලැයිස්තුව");
        p("new", "නව");
        p("Song added to your library", "ගීතය ඔබේ පුස්තකාලයට එක් කළා");
        p("You already have this song", "මෙම ගීතය දැනටමත් ඔබ සතුව ඇත");
        p("Notes", "ස්වර");
        p("Changes", "මාරු");
        p("Finder", "සොයන්න");
        p("Scales", "ස්කේල්");
        p("Chords", "කෝඩ්");
        p("Watch and hear every note of a scale or chord, one at a time, with the finger to use.", "ස්කේලයක හෝ කෝඩයක සෑම ස්වරයක්ම, භාවිතා කළ යුතු ඇඟිල්ල සමඟ, එකින් එක බලන්න සහ අසන්න.");
        p("Shape", "හැඩය");
        p("Chord shape", "කෝඩ් හැඩය");
        p("Arpeggio", "ආපෙජියෝ");
        p("scale", "ස්කේලය");
        p("chord", "කෝඩය");
        p("arpeggio", "ආපෙජියෝ");
        p("3 notes per string", "තතකට ස්වර 3");
        p("Box shape", "කොටු හැඩය");
        p("String by string, as you hold it", "අල්ලන ආකාරයට, තතෙන් තත");
        p("Every chord note in this position", "මෙම ස්ථානයේ සියලු කෝඩ් ස්වර");
        p("NOTES", "ස්වර");
        p("Play", "වාදනය");
        p("Up", "ඉහළට");
        p("Down", "පහළට");
        p("Up and down", "ඉහළට සහ පහළට");
        p("Loop on", "නැවත නැවත");
        p("Play once", "එක් වරක්");
        p("READY", "සූදානම්");
        p("ASCENDING", "ආරෝහණ");
        p("DESCENDING", "අවරෝහණ");
        p("NOTE", "ස්වරය");
        p("OPEN STRING", "විවෘත තත");
        p("FINGER", "ඇඟිල්ල");
        p("Tap any note on the neck to hear it. White rings mark the root.", "අසන්නට ඕනෑම ස්වරයක් තට්ටු කරන්න. සුදු වළලු මූල ස්වරය පෙන්වයි.");
        p("TEMPO", "වේගය");
        p("1 note a beat", "තාලයකට ස්වර 1");
        p("2 notes a beat", "තාලයකට ස්වර 2");
        p("notes a beat", "තාලයකට ස්වර");
        p("Auto-play on", "ස්වයං වාදනය සක්‍රීයයි");
        p("Auto-play off", "ස්වයං වාදනය අක්‍රීයයි");
        p("Very slow", "ඉතා සෙමින්");
        p("Slow", "සෙමින්");
        p("Medium", "මධ්‍යම");
        p("Fast", "වේගයෙන්");
        p("Very fast", "ඉතා වේගයෙන්");
        p("notes a second", "තත්පරයකට ස්වර");
        p("Tuning", "සුසරය");
        p("Sinhala letters", "සිංහල අකුරු");
        p("Converted. Check a few words, then Save. Tap Undo to go back.", "පරිවර්තනය කළා. වචන කිහිපයක් පරීක්ෂා කර සුරකින්න. ආපසු යාමට අහෝසි කරන්න ඔබන්න.");
        p("Undo Sinhala letters?", "සිංහල අකුරු අහෝසි කරන්නද?");
        p("This goes back to the English letters. Changes you made after converting will be lost.", "මෙය ඉංග්‍රීසි අකුරු වෙත ආපසු යයි. පරිවර්තනයෙන් පසු ඔබ කළ වෙනස්කම් නැති වේ.");
        p("Song words", "ගීත පද");
        p("Show Singlish lyrics in Sinhala letters", "ඉංග්‍රීසි අකුරින් ලියූ පද සිංහල අකුරින් පෙන්වන්න");
        p("As written", "ලියූ ලෙස");
        p("Words in Sinhala letters", "පද සිංහල අකුරින්");
        p("Converts Singlish when shown; your saved song doesn't change", "පෙන්වන විට පමණක් පරිවර්තනය වේ; සුරැකි ගීතය වෙනස් නොවේ");
        p("No Singlish words to convert", "පරිවර්තනයට ඉංග්‍රීසි අකුරු පද නැත");
        p("Converted to Sinhala letters", "සිංහල අකුරට පරිවර්තනය කළා");
        p("Check a few words: Singlish spelling varies, so some may need a small fix. Nothing is saved until you tap Save.", "වචන කිහිපයක් පරීක්ෂා කරන්න: සමහර ඒවාට සුළු නිවැරදි කිරීමක් අවශ්‍ය විය හැක. සුරකින්න ඔබන තුරු කිසිවක් සුරැකෙන්නේ නැත.");
        p("Keep", "තබා ගන්න");
        p("Undo", "අහෝසි කරන්න");

        // ── Songs ──
        p("+  Add song", "+  ගීතයක් එක් කරන්න");
        p("↑  Upload lyrics", "↑  පද රචනය උඩුගත කරන්න");
        p("◉  Scan with camera", "◉  කැමරාවෙන් ස්කෑන් කරන්න");
        p("Setlists", "ගීත ලැයිස්තු");
        p("Backup", "උපස්ථය");
        p("Your songs and free songs", "ඔබේ ගීත සහ නොමිලේ ගීත");
        p("In your library", "ඔබේ ගීත අතර");
        p("No saved songs match", "ගැළපෙන ගීත නැත");
        p("Free", "නොමිලේ");
        p("Saved", "සුරැකි");
        p("Chords and tabs  ↗", "කෝඩ්ස් සහ ටැබ්ස්  ↗");
        p("YouTube lesson  ↗", "YouTube පාඩම  ↗");

        // ── Song screen ──
        p("Original key", "මුල් ස්වරය");
        p("Capo ▾", "කැපෝ ▾");
        p("Wrap to screen", "තිරයට ගළපන්න");
        p("As typed", "ටයිප් කළ ලෙසම");
        p("Stage mode", "වේදිකා ප්‍රකාරය");
        p("+ Setlist", "+ ලැයිස්තුවට");
        p("Pedal", "පැඩලය");
        p("♩ Metronome", "♩ මෙට්‍රොනෝමය");
        p("Metronome", "මෙට්‍රොනෝමය");
        p("⏱ Length", "⏱ දිග");
        p("▶  Auto-scroll", "▶  ස්වයං අනුචලනය");
        p("❚❚  Pause", "❚❚  විරාමය");
        p("Edit", "සංස්කරණය");
        p("Delete", "මකන්න");
        p("Close", "වසන්න");
        p("Remove", "ඉවත් කරන්න");
        p("beats per minute", "මිනිත්තුවට තාල");
        p("Tap along with the song to set the tempo", "වේගය සැකසීමට ගීතයට අනුව තට්ටු කරන්න");
        p("Beats per bar  ", "බාර් එකකට තාල  ");
        p("▶  Start", "▶  අරඹන්න");

        // ── Song editor ──
        p("Cancel", "අවලංගු කරන්න");
        p("Save", "සුරකින්න");
        p("Add song", "ගීතයක් එක් කරන්න");
        p("Edit song", "ගීතය සංස්කරණය");
        p("Paste", "අලවන්න");
        p("↑  Upload file", "↑  ගොනුවක් උඩුගත කරන්න");
        p("Add section", "කොටසක් එක් කරන්න");

        // ── Setlists ──
        p("+ New setlist", "+ නව ලැයිස්තුවක්");
        p("▶  Play set", "▶  ලැයිස්තුව වාදනය");
        p("+ Add songs", "+ ගීත එක් කරන්න");
        p("Rename or delete", "නම වෙනස් කිරීම / මැකීම");

        // ── Tuner ──
        p("Play a string", "තතක් වාදනය කරන්න");
        p("Tune up ↑", "ඉහළට සුසර කරන්න ↑");
        p("Tune down ↓", "පහළට සුසර කරන්න ↓");
        p("In tune ✓", "සුසරයි ✓");
        p("Auto: play any string", "ස්වයංක්‍රීය: ඕනෑම තතක් වාදනය කරන්න");
        p("Tap a string to tune only that one. Long-press to hear it.", "එම තත පමණක් සුසර කිරීමට එය ඔබන්න. ශබ්දය ඇසීමට දිගු වේලාවක් ඔබාගෙන සිටින්න.");

        // ── Practice ──
        p("Note quiz", "ස්වර ප්‍රශ්නාවලිය");
        p("Chord changes", "කෝඩ් මාරු කිරීම");
        p("Chord finder", "කෝඩ් හඳුනාගැනීම");
        p("Learn where every note is. Name the note shown, or find a note on a given string.",
                "සෑම ස්වරයක්ම පිහිටා ඇති තැන ඉගෙන ගන්න. පෙන්වන ස්වරය නම් කරන්න, නැත්නම් දී ඇති තතේ ස්වරයක් සොයන්න.");
        p("Name the note", "ස්වරය නම් කරන්න");
        p("Find the note", "ස්වරය සොයන්න");
        p("Frets", "ෆ්‍රෙට්");
        p("Natural notes", "ස්වභාවික ස්වර");
        p("All notes", "සියලු ස්වර");
        p("Which note is this?", "මේ කුමන ස්වරයද?");
        p("Right!", "හරි!");
        p("It's", "මෙය");
        p("Find", "සොයන්න");
        p("Here it is", "මෙන්න තිබෙන තැන");
        p("streak", "අඛණ්ඩව");
        p("best", "හොඳම");
        p("Tap the fret on that string where the note is.", "එම තතේ ස්වරය ඇති ෆ්‍රෙට් එක ඔබන්න.");
        p("Use the string shown in the question", "ප්‍රශ්නයේ සඳහන් තත භාවිත කරන්න");
        p("6th (low E)", "6 වන තත (පහළ E)");
        p("5th (A)", "5 වන තත (A)");
        p("4th (D)", "4 වන තත (D)");
        p("3rd (G)", "3 වන තත (G)");
        p("2nd (B)", "2 වන තත (B)");
        p("1st (high E)", "1 වන තත (ඉහළ E)");
        p("Switch between two chords as many times as you can in one minute. Do it daily and watch your best score grow.",
                "මිනිත්තුවක් තුළ කෝඩ් දෙකක් අතර හැකි තරම් වාර ගණනක් මාරු වන්න. දිනපතා කර ඔබේ හොඳම ලකුණු වැඩිවන හැටි බලන්න.");
        p("Tap a chord below to change the highlighted one.", "ඉස්මතු කළ කෝඩ් එක වෙනස් කිරීමට පහතින් කෝඩ් එකක් ඔබන්න.");
        p("Tap here each time you change", "කෝඩ් එක මාරු කරන සෑම වරම මෙතන ඔබන්න");
        p("Start 1 minute", "මිනිත්තුවක් අරඹන්න");
        p("Count by listening", "සවන් දී ගණන් කරන්න");
        p("Count by tapping", "ඔබා ගණන් කරන්න");
        p("Listening: play the two chords and I'll count the changes", "සවන් දෙමින්: කෝඩ් දෙක වාදනය කරන්න, මාරු ගණන ගණන් කරනු ලැබේ");
        p("Heard", "ඇසුණේ");
        p("New best!", "නව වාර්තාවක්!");
        p("changes", "මාරු");
        p("Best is", "හොඳම");
        p("Strum a chord and let it ring. The app names it and shows how to play it.",
                "කෝඩ් එකක් වාදනය කර නාද වෙන්න දෙන්න. ඇප් එක එහි නම සහ වාදනය කරන ආකාරය පෙන්වයි.");
        p("Tap Listen to start", "ආරම්භ කිරීමට සවන් දෙන්න ඔබන්න");
        p("Listening… strum a chord", "සවන් දෙමින්… කෝඩ් එකක් වාදනය කරන්න");
        p("Sure", "විශ්වාසයි");
        p("Likely", "බොහෝ විට");
        p("Best guess", "හොඳම අනුමානය");
        p("Recently heard", "මෑතකදී ඇසුණු");
        p("Works best with one guitar, little background noise, and the phone near the sound hole. Clean open chords are easiest.",
                "එක් ගිටාරයක්, අඩු පසුබිම් ශබ්දයක් සහ ගිටාරයේ සිදුර අසල දුරකථනය තිබෙන විට හොඳින් ක්‍රියා කරයි. පැහැදිලි විවෘත කෝඩ් හඳුනාගැනීම පහසුයි.");

        // ── Crash protection and backup reminder ──
        p("FretFinder closed by itself", "FretFinder ඉබේම වැසී ගියා");
        p("Sorry about that. Your songs are safe. Send a report so it can be fixed?", "ඒ ගැන කනගාටුයි. ඔබේ ගීත ආරක්ෂිතයි. එය නිවැරදි කිරීමට වාර්තාවක් යවන්නද?");
        p("Send report", "වාර්තාව යවන්න");
        p("No thanks", "එපා");
        p("Report a problem", "ගැටලුවක් දන්වන්න");
        p("Automatic backup has stopped", "ස්වයංක්‍රීය උපස්ථය නතර වී ඇත");
        p("The backup file can't be reached any more. Choose where to keep it again.", "උපස්ථ ගොනුවට පිවිසිය නොහැක. එය තබන තැන නැවත තෝරන්න.");
        p("Back up your songs", "ඔබේ ගීත උපස්ථ කරන්න");
        p("songs", "ගීත");
        p("no backup file yet", "තවම උපස්ථ ගොනුවක් නැත");
        p("Last backup", "අවසන් උපස්ථය");
        p("days ago", "දිනකට පෙර");
        p("Choose a place once, such as Google Drive. After that it saves by itself.", "Google Drive වැනි තැනක් එක් වරක් තෝරන්න. ඉන්පසු එය ඉබේම සුරැකේ.");
        p("Choose a place", "තැනක් තෝරන්න");
        p("Later", "පසුව");
        p("Stage mode couldn't open for this song", "මෙම ගීතයට වේදිකා ආකාරය විවෘත කළ නොහැකි විය");
        p("Couldn't finish that recording. Try a shorter one.", "එම පටිගත කිරීම අවසන් කළ නොහැකි විය. කෙටි එකක් උත්සාහ කරන්න.");

        // ── FretFinder's server ──
        p("Before you start", "ආරම්භ කිරීමට පෙර");
        p("To read a photo or write a song's words, FretFinder sends the photo or recording to Google through its own server. The server doesn't keep it.", "ඡායාරූපයක් කියවීමට හෝ ගීතයක වචන ලිවීමට, FretFinder එම ඡායාරූපය හෝ පටිගත කිරීම තමන්ගේම සේවාදායකයක් හරහා Google වෙත යවයි. සේවාදායකය එය තබා නොගනී.");
        p("Not now", "දැන් නොවේ");
        p("Continue", "ඉදිරියට");
        p("Use my own key", "මගේම යතුර භාවිත කරන්න");
        p("Couldn't scan", "ස්කෑන් කළ නොහැකි විය");
        p("No internet connection. Writing the words needs internet.", "අන්තර්ජාල සම්බන්ධතාවක් නැත. වචන ලිවීමට අන්තර්ජාලය අවශ්‍යයි.");
        p("You've used today's free scans. More tomorrow.", "අද නොමිලේ ලැබෙන ස්කෑන් අවසන්. හෙට නැවත උත්සාහ කරන්න.");
        p("Free scanning is full for today. Try again tomorrow.", "අද සඳහා නොමිලේ ස්කෑන් කිරීම පිරී ඇත. හෙට නැවත උත්සාහ කරන්න.");
        p("Free scanning is full for this month.", "මෙම මාසය සඳහා නොමිලේ ස්කෑන් කිරීම පිරී ඇත.");
        p("You've used this month's free songs.", "මෙම මාසයේ නොමිලේ ලැබෙන ගීත අවසන්.");
        p("You've used today's free songs. More tomorrow.", "අද නොමිලේ ලැබෙන ගීත අවසන්. හෙට නැවත උත්සාහ කරන්න.");
        p("Writing words is full for today. Try again tomorrow.", "අද සඳහා වචන ලිවීම පිරී ඇත. හෙට නැවත උත්සාහ කරන්න.");
        p("Writing words is full for this month.", "මෙම මාසය සඳහා වචන ලිවීම පිරී ඇත.");
        p("Too many people are using this right now. Try again in a minute.", "දැන් බොහෝ දෙනෙක් මෙය භාවිත කරති. මිනිත්තුවකින් නැවත උත්සාහ කරන්න.");
        p("That file couldn't be read.", "එම ගොනුව කියවිය නොහැකි විය.");
        p("FretFinder's server has a problem. Try again later.", "FretFinder සේවාදායකයේ ගැටලුවක් ඇත. පසුව නැවත උත්සාහ කරන්න.");
        p("Scanning and writing words are paused for now.", "ස්කෑන් කිරීම සහ වචන ලිවීම දැනට නවතා ඇත.");
    }

    public static void init(Context c) {
        if (loaded) return;
        loaded = true;
        si = c.getSharedPreferences("app", Context.MODE_PRIVATE).getBoolean("sinhala", false);
    }

    public static boolean sinhala() { return si; }

    public static void setSinhala(Context c, boolean on) {
        si = on;
        c.getSharedPreferences("app", Context.MODE_PRIVATE).edit().putBoolean("sinhala", on).apply();
    }

    /** The text in the chosen language (falls back to English). */
    public static String t(String en) {
        if (!si || en == null) return en;
        String s = SI.get(en);
        return s == null ? en : s;
    }
}
