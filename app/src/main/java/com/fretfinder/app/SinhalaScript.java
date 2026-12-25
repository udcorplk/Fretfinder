package com.fretfinder.app;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Singlish (Sinhala written in English letters) → Sinhala script, following the most common spelling habits:
 * th→ත, t→ට, d→ද, nd→ඳ, ng→ඟ, mb→ඹ, ee→ඊ, oo→ඌ, aa→ආ, ae→ඇ, a consonant with no vowel gets ්,
 * "pr"/"kr"… become ර්‍ cluster (ප්‍ර), "ty"/"ly"… become ය්‍ cluster, a word-final "e" is read long (ේ, as in මගේ).
 * Pure Java (testable off-device).
 */
public final class SinhalaScript {
    private SinhalaScript() {}

    private static final String ZWJ = "‍";
    private static final String HAL = "්";

    // consonants, longest spellings first
    private static final String[][] CONS = {
            {"chh", "ඡ"}, {"ndh", "ඳ"}, {"ksh", "ක්ෂ"},
            {"th", "ත"}, {"dh", "ද"}, {"kh", "ඛ"}, {"gh", "ඝ"}, {"ch", "ච"}, {"sh", "ශ"}, {"bh", "භ"}, {"ph", "ඵ"},
            {"nd", "ඳ"}, {"ng", "ඟ"}, {"mb", "ඹ"}, {"ny", "ඤ"}, {"gn", "ඥ"},
            {"k", "ක"}, {"g", "ග"}, {"c", "ක"}, {"j", "ජ"}, {"t", "ට"}, {"d", "ද"}, {"n", "න"}, {"p", "ප"}, {"b", "බ"},
            {"m", "ම"}, {"y", "ය"}, {"r", "ර"}, {"l", "ල"}, {"w", "ව"}, {"v", "ව"}, {"s", "ස"}, {"h", "හ"}, {"f", "ෆ"},
            {"z", "ස"}, {"q", "ක"}, {"x", "ක්ස"},
    };
    // vowels: {spelling, independent letter, sign after a consonant}
    private static final String[][] VOW = {
            {"aae", "ඈ", "ෑ"}, {"aa", "ආ", "ා"}, {"ae", "ඇ", "ැ"}, {"ai", "ඓ", "ෛ"}, {"au", "ඖ", "ෞ"},
            {"ii", "ඊ", "ී"}, {"ee", "ඊ", "ී"}, {"ea", "ඇ", "ැ"}, {"uu", "ඌ", "ූ"}, {"oo", "ඌ", "ූ"},
            {"a", "අ", ""}, {"i", "ඉ", "ි"}, {"u", "උ", "ු"}, {"e", "එ", "ෙ"}, {"o", "ඔ", "ො"},
    };

    private static final Pattern WORD = Pattern.compile("[A-Za-z]+");
    private static final Pattern TOKEN = Pattern.compile("[^\\s|]+");
    private static final java.util.Set<String> R_CLUSTER = new java.util.HashSet<String>(java.util.Arrays.asList(
            "k", "g", "t", "d", "th", "dh", "p", "b", "bh", "ph", "kh", "gh", "s", "sh", "ch", "j", "f", "c", "v"));
    private static final java.util.Set<String> Y_CLUSTER = new java.util.HashSet<String>(java.util.Arrays.asList(
            "k", "g", "t", "d", "th", "dh", "p", "b", "bh", "m", "l", "s", "sh", "v", "w", "h", "j", "ch", "kh"));
    private static final Pattern INFO = Pattern.compile("(?i)\\b(key|time|capo|tempo|bpm|tuning)\\s*:");
    private static final Pattern REPEAT = Pattern.compile("^\\(?(?:[xX×]\\d+|\\d+[xX×])\\)?[.,:;!]*$");
    /** English words common on chord sheets: left in English. */
    private static final java.util.Set<String> KEEP = new java.util.HashSet<String>(java.util.Arrays.asList(
            "version", "key", "time", "capo", "tempo", "bpm", "intro", "outro", "chorus", "verse", "bridge", "solo",
            "interlude", "inter", "repeat", "music", "lyrics", "melody", "tuning", "standard", "original", "feat", "ft",
            "remake", "live", "cover", "medley", "nonstop", "strum", "strumming", "chords", "chord", "guitar",
            "instrumental", "coda", "riff", "fade", "pre", "by", "hook", "ending", "end", "nc", "pattern",
            "various", "artist", "artists", "band", "karaoke", "acoustic", "unplugged", "calypso", "official", "video",
            "audio", "lyric", "song", "songs", "hindi", "english", "sinhala", "tamil", "wikipedia", "rap", "baila",
            "you", "your", "what", "door", "nurse", "love", "baby", "yeah", "the", "and", "darling", "honey", "girl",
            "boy", "taxi", "dance", "ok", "okay", "hello", "bye", "happy", "birthday", "oh", "hey", "my", "i", "sweet",
            "heart", "fret", "pizza", "fashion", "last", "hmm", "mmm", "mmmm", "ooh", "aah", "ahh", "ohh", "uh", "la", "lala", "lalala"));

    /** Words that mark a Hindi (or other non-Sinhala) song written in English letters: such songs are left as they are. */
    private static final java.util.Set<String> HINDI = new java.util.HashSet<String>(java.util.Arrays.asList(
            "tum", "hai", "hain", "mera", "meri", "mere", "tera", "teri", "tere", "dil", "zindagi", "kyun", "kyunki",
            "mujhe", "tujhe", "tujhse", "pyaar", "pyar", "sanam", "nahi", "nahin", "kya", "kaisa", "hum", "saath", "saans",
            "waqt", "dard", "aashiqui", "toh", "sabhi", "jeete", "ghamon", "roz", "naam", "karta", "karti", "hoon", "bin",
            "ishq", "jaana", "jaan", "yaar", "bas", "tumhi", "chain", "aankhon", "raat", "baat", "kabhi", "phir", "abhi"));

    /** True if the text looks like a Hindi song in English letters (then it isn't converted). */
    public static boolean looksHindi(String text) {
        Matcher w = WORD.matcher(text);
        int all = 0, hi = 0;
        while (w.find()) { all++; if (HINDI.contains(w.group().toLowerCase(java.util.Locale.ROOT))) hi++; }
        return hi >= 6 && hi * 100 >= all * 8;
    }

    /** Short known words that also start longer words (පිළිගන්න, කළුගල). */
    private static final java.util.Set<String> PREFIX = new java.util.HashSet<String>(java.util.Arrays.asList("pili", "kalu"));

    /** "-ala" words that are nouns, not "having done" (which end long: කරලා). */
    private static final java.util.Set<String> SHORT_ALA = new java.util.HashSet<String>(java.util.Arrays.asList(
            "vishala", "visala", "mangala", "sithala", "komala", "kamala", "kulamala", "thumpala", "kiwala", "kokila"));

    /**
     * Common song words that Singlish usually writes without long vowels (o for ෝ, a for ා), so rules alone get them
     * wrong. Checked before the rules. Words the person corrects in the editor are added on top (see learned).
     */
    private static final java.util.Map<String, String> DICT = new java.util.HashMap<String, String>();
    static {
        String[] d = {
                "asoka", "අශෝක", "soka", "ශෝක", "shoka", "ශෝක", "sokaya", "ශෝකය", "shokaya", "ශෝකය", "sokayen", "ශෝකයෙන්",
                "loke", "ලෝකේ", "lokaya", "ලෝකය", "lokaye", "ලෝකයේ", "lokayata", "ලෝකයට",
                "adara", "ආදර", "adaraya", "ආදරය", "adarayak", "ආදරයක්", "adarayata", "ආදරයට", "adaren", "ආදරෙන්",
                "adarei", "ආදරෙයි", "adarey", "ආදරේ", "adare", "ආදරේ", "adaraye", "ආදරයේ",
                "prema", "ප්‍රේම", "premaya", "ප්‍රේමය", "premayak", "ප්‍රේමයක්", "premaye", "ප්‍රේමයේ",
                "numba", "නුඹ", "nuba", "නුඹ", "numbe", "නුඹේ", "nube", "නුඹේ", "numbata", "නුඹට", "nubata", "නුඹට",
                "langa", "ළඟ", "langata", "ළඟට", "lagata", "ළඟට", "langin", "ළඟින්", "rala", "රළ", "ralu", "රළ",
                "sansare", "සංසාරේ", "sansaraya", "සංසාරය", "samsare", "සංසාරේ",
                "mawa", "මාව", "mawath", "මාවත්", "mata", "මට", "matath", "මටත්",
                "sinawa", "සිනාව", "sinawe", "සිනාවේ", "sinaha", "සිනහ", "kumariye", "කුමාරියේ", "kumariya", "කුමාරිය",
                "ahasa", "අහස", "ahase", "අහසේ", "tharu", "තරු", "hada", "හද", "hade", "හදේ",
                "muhuda", "මුහුද", "muhude", "මුහුදේ", "wassa", "වැස්ස", "wahi", "වැහි", "diya", "දිය",
                "himi", "හිමි", "dura", "දුර", "hari", "හරි", "tharam", "තරම්", "yanna", "යන්න", "kohe", "කොහේ",
                "mokada", "මොකද", "hoda", "හොඳ", "honda", "හොඳ", "bohoma", "බොහොම", "bohomayak", "බොහොමයක්",
                "dakala", "දැකලා", "dakka", "දැක්කා", "dakinna", "දකින්න", "kiyala", "කියලා", "wela", "වෙලා",
                "inne", "ඉන්නේ", "enne", "එන්නේ", "yanne", "යන්නේ", "denne", "දෙන්නේ", "kiyanne", "කියන්නේ",
                "nae", "නෑ", "na", "නෑ", "neha", "නැහැ", "nehe", "නැහැ", "ne", "නේ", "me", "මේ", "e", "ඒ",
                "oyage", "ඔයාගේ", "oya", "ඔයා", "oyata", "ඔයාට", "oyath", "ඔයාත්",
                "magen", "මගෙන්", "mage", "මගේ", "ape", "අපේ", "obe", "ඔබේ", "obata", "ඔබට", "obage", "ඔබගේ",
                "sanda", "සඳ", "sandai", "සඳයි", "sande", "සඳේ",
                "gee", "ගී", "geeya", "ගීය", "geetha", "ගීත", "geethaya", "ගීතය", "geethe", "ගීතේ",
                "jeewithe", "ජීවිතේ", "jeewithaya", "ජීවිතය", "jeewithayata", "ජීවිතයට", "jiwithe", "ජීවිතේ",
                "sihina", "සිහින", "sihine", "සිහිනේ", "sihinayak", "සිහිනයක්", "sihinen", "සිහිනෙන්",
                "mal", "මල්", "male", "මලේ", "malak", "මලක්", "pem", "පෙම්", "pema", "පෙම",
                "sri", "ශ්‍රී", "shri", "ශ්‍රී", "lanka", "ලංකා", "lankawe", "ලංකාවේ",
                // ළ, ණ, ඩ and ඇ that Singlish writes as l, n, d and a/e
                "kolaba", "කොළඹ", "kolabata", "කොළඹට", "kolamba", "කොළඹ", "yali", "යළි", "mulu", "මුළු", "kalu", "කළු",
                "walalu", "වළලු", "yalu", "යාළු", "yaluwa", "යාළුවා", "yaluwo", "යාළුවෝ", "sulaga", "සුළඟ", "sulanga", "සුළඟ",
                "thanakola", "තණකොළ", "kola", "කොළ", "lande", "ළඳේ", "landa", "ළඳ", "landune", "ළඳුනේ", "pela", "පෙළ",
                "muhuna", "මුහුණ", "muhune", "මුහුණේ", "muhunata", "මුහුණට", "pana", "පණ", "pane", "පණේ", "pamanai", "පමණයි",
                "pamanak", "පමණක්", "pamana", "පමණ", "guna", "ගුණ", "gunawath", "ගුණවත්", "iranama", "ඉරණම", "iranam", "ඉරණම්",
                "udarata", "උඩරට", "udin", "උඩින්", "uda", "උඩ", "egoda", "එගොඩ", "ida", "ඉඩ", "dandu", "දඬු",
                "nathi", "නැති", "nethi", "නැති", "nathe", "නැතේ", "natha", "නැත", "nathuwa", "නැතුව", "nathiwa", "නැතිව",
                "weli", "වැලි", "age", "ඇගේ", "as", "ඇස්", "meda", "මැද", "kele", "කැලේ", "heti", "හැටි", "hati", "හැටි",
                "beri", "බැරි", "bandi", "බැඳි", "benda", "බැඳ", "watuna", "වැටුණා", "wahipoda", "වැහිපොද",
                "awidina", "ඇවිදින", "awidinne", "ඇවිදින්නේ", "dekala", "දැකලා", "dan", "දැන්", "den", "දැන්",
                // long vowels Singlish leaves out
                "kumari", "කුමාරි", "kumariye", "කුමාරියේ", "wedana", "වේදනා", "wedanawa", "වේදනාව", "nona", "නෝනා",
                "epa", "එපා", "eda", "එදා", "awe", "ආවේ", "aye", "ආයේ", "ai", "ඇයි", "sina", "සිනා", "soya", "සොයා",
                "naa", "නෑ", "baa", "බෑ", "ra", "රෑ", "raa", "රෑ", "ko", "කෝ", "ho", "හෝ", "man", "මං", "nisa", "නිසා",
                "neda", "නේද", "naha", "නැහැ", "kohedo", "කොහේදෝ", "mei", "මී", "rosa", "රෝස", "sheela", "ශීලා",
                "asa", "ආසා", "aasha", "ආශා", "dala", "දාලා", "keewa", "කීවා", "kiwwa", "කිව්වා", "karaya", "කාරයා",
                "manike", "මැණිකේ", "menike", "මැණිකේ", "menikela", "මැණිකේලා", "manikela", "මැණිකේලා", "manika", "මැණික",
                "welawa", "වෙලාව", "welawe", "වෙලාවේ", "lalana", "ලලනා", "lalanawak", "ලලනාවක්", "manaliye", "මනාලියේ",
                "mithraya", "මිත්‍රයා", "sagaraya", "සාගරය", "sagare", "සාගරේ", "vishala", "විශාල", "visala", "විශාල",
                "thushara", "තුෂාර", "pushpitha", "පුෂ්පිත", "prarthana", "ප්‍රාර්ථනා", "rejina", "රැජින", "rejini", "රැජිනි",
                "rejiniye", "රැජිනියේ", "aadaraey", "ආදරේ", "ea", "ඒ", "tibena", "තිබෙන", "sansara", "සංසාර",
                "sansaara", "සංසාර", "sinhala", "සිංහල", "hansa", "හංස", "maga", "මඟ", "mage", "මගේ",
                // Sanskrit-origin words: න්ද, not ඳ
                "sundari", "සුන්දරී", "sundara", "සුන්දර", "sundaraya", "සුන්දරය", "mandire", "මන්දිරේ", "mandiraya", "මන්දිරය",
                "chandra", "චන්ද්‍ර", "nandana", "නන්දන", "ananda", "ආනන්ද", "indra", "ඉන්ද්‍ර",
                "kopa", "කෝප", "sithala", "සීතල", "winoda", "විනෝද", "andakara", "අඳකාර", "bhayanaka", "භයානක",
                "kakiri", "කැකිරි", "kirana", "කිරණ", "tharuna", "තරුණ", "sagara", "සාගර", "aadara", "ආදර",
                "gihilla", "ගිහිල්ලා", "sinha", "සිංහ", "wetuna", "වැටුණා", "wetune", "වැටුණේ", "watune", "වැටුණේ", "awilla", "ඇවිල්ලා", "wetila", "වැටිලා", "aruna", "අරුණ", "pili", "පිළි"
        };
        for (int i = 0; i + 1 < d.length; i += 2) DICT.put(d[i], d[i + 1]);
    }

    /** Words the person corrected in the editor (Singlish → their Sinhala). Set by the app at start-up. */
    private static volatile java.util.Map<String, String> learned = new java.util.HashMap<String, String>();

    public static void setLearned(java.util.Map<String, String> m) { learned = m == null ? new java.util.HashMap<String, String>() : m; }

    /** Converts every Latin-letter word in the text; chords, repeat marks, English labels and everything else stay. */
    public static String fromSinglish(String text) { return convert(text, null); }

    /** True if the text has Latin letters worth converting. */
    public static boolean hasLatin(String text) { return WORD.matcher(text).find(); }

    /**
     * Converts text; if map is given (length text.length()+1) it is filled with, for each input index, the output index
     * of the start of the syllable that input character belongs to. Used to keep chords over the same syllable.
     */
    static String convert(String text, int[] map) {
        StringBuilder out = new StringBuilder();
        Matcher t = TOKEN.matcher(text);
        int last = 0;
        while (t.find()) {
            copy(text, last, t.start(), out, map);
            String tok = t.group();
            String core = tok.replaceAll("^[(\\[\"'“‘]+|[)\\]\"'”’.,:;!?]+$", "");
            boolean keep = core.isEmpty()
                    || (Character.isUpperCase(core.charAt(0)) && ChordUtils.isChord(core))
                    || REPEAT.matcher(tok).matches()
                    || ChordUtils.isChordLine(tok)                       // chords in bar notation: [/C/-/Dm/-/]
                    || KEEP.contains(core.toLowerCase(java.util.Locale.ROOT));
            if (keep) copy(text, t.start(), t.end(), out, map);
            else {
                Matcher w = WORD.matcher(tok);
                int l2 = 0;
                while (w.find()) {
                    copy(text, t.start() + l2, t.start() + w.start(), out, map);
                    int[] sub = new int[w.group().length() + 1];
                    int base = out.length();
                    out.append(word(w.group(), sub));
                    if (map != null) for (int k = 0; k < w.group().length(); k++) map[t.start() + w.start() + k] = base + sub[k];
                    l2 = w.end();
                }
                copy(text, t.start() + l2, t.end(), out, map);
            }
            last = t.end();
        }
        copy(text, last, text.length(), out, map);
        if (map != null) map[text.length()] = out.length();
        return out.toString();
    }

    private static void copy(String text, int from, int to, StringBuilder out, int[] map) {
        for (int i = from; i < to; i++) {
            if (map != null) map[i] = out.length();
            out.append(text.charAt(i));
        }
    }

    static String word(String w) { return word(w, null); }

    /** One Latin word → Sinhala. m (length w.length()+1), if given, gets the output offset of each input letter's syllable. */
    static String word(String w, int[] m) {
        String lw = w.toLowerCase(java.util.Locale.ROOT);
        String known = learned.get(lw);
        if (known == null) known = DICT.get(lw);
        if (known != null) {
            if (m != null) {   // spread the letters over the word, on syllable starts
                for (int k = 0; k < w.length(); k++) m[k] = syllableStart(known, Math.round((float) k * known.length() / w.length()));
                m[w.length()] = known.length();
            }
            return known;
        }
        // a known word plus an ending: ප්‍රේම+යෙන්, කුමාරි+ය, නැති+විට, පිළි+ගන්න
        for (int len = Math.min(lw.length() - 1, 12); len >= 4; len--) {
            String key = lw.substring(0, len), rest = lw.substring(len);
            String stem = learned.get(key);
            if (stem == null) stem = DICT.get(key);
            if (stem == null || (len < 5 && !PREFIX.contains(key)) || rest.length() > 8 || rest.length() < 2
                    || "aeiou".indexOf(rest.charAt(0)) >= 0 || "aiu".indexOf(key.charAt(len - 1)) < 0) continue;
            int[] sub = m == null ? null : new int[rest.length() + 1];
            String tail = word(w.substring(len), sub);
            if (rest.endsWith("o") && tail.endsWith("ො")) tail = tail.substring(0, tail.length() - 1) + "ෝ";   // රැජිනියෝ
            if (m != null) {
                for (int k = 0; k < len; k++) m[k] = syllableStart(stem, Math.round((float) k * stem.length() / len));
                for (int k = 0; k <= rest.length(); k++) m[len + k] = stem.length() + sub[k];
            }
            return stem + tail;
        }
        if (lw.equals("sri") || lw.equals("shri")) {
            if (m != null) java.util.Arrays.fill(m, 0);
            String r = "ශ්" + ZWJ + "රී";
            if (m != null) m[w.length()] = r.length();
            return r;
        }
        StringBuilder out = new StringBuilder();
        int i = 0, n = lw.length();
        int longA = -1;      // index of an "a" to write long (ා)
        int pastN = -1;      // index of an "n" to write as ණ (past tense -උණා)
        if (lw.matches(".+nawa")) longA = n - 1;                                        // යනවා, එනවා
        else if (lw.matches(".+nawa(ne|da|lu|ta)")) longA = n - 3;                     // යනවානේ, යනවාද
        else {
            int syl = lw.replaceAll("[^aeiou]+", " ").trim().split(" ").length;
            if (syl >= 3 && lw.matches(".*([^aeiou](ala|ila)|aala)") && !SHORT_ALA.contains(lw)) longA = n - 1;     // කරලා, ලියාලා
            if (syl >= 3 && lw.matches(".*[^aeiou]una")) { longA = n - 1; pastN = n - 2; }                         // හිතුණා
            if (syl >= 3 && lw.matches(".*[^aeiou]une")) pastN = n - 2;                                             // හිතුණේ
        }
        while (i < n) {
            int unitStart = out.length(), from = i;
            String[] c = match(CONS, lw, i);
            if (c != null) {
                String letter = c[1];
                // mid-word capitals: L → ළ, N → ණ
                if (i > 0 && w.charAt(i) == 'L' && c[0].equals("l")) letter = "ළ";
                if (i > 0 && w.charAt(i) == 'N' && c[0].equals("n")) letter = "ණ";
                if (c[0].equals("n") && (i == pastN || (i > 0 && lw.charAt(i - 1) == 'r'))) letter = "ණ";   // ස්වර්ණ, හිතුණා
                int j = i + c[0].length();
                // r / y clusters: consonant + r/y + vowel → ්‍ර / ්‍ය
                boolean rOk = j < n - 1 && lw.charAt(j) == 'r' && R_CLUSTER.contains(c[0]);
                boolean yOk = j < n - 1 && lw.charAt(j) == 'y' && Y_CLUSTER.contains(c[0]);
                if ((rOk || yOk) && match(VOW, lw, j + 1) != null) {
                    letter = letter + HAL + ZWJ + (lw.charAt(j) == 'r' ? "ර" : "ය");
                    j++;
                }
                String[] v = match(VOW, lw, j);
                if (v != null) {
                    String sign = v[2];
                    int end = j + v[0].length();
                    while (end < n && v[0].length() == 2 && v[0].charAt(0) == v[0].charAt(1) && lw.charAt(end) == v[0].charAt(1)) end++;   // "maaa" = මා
                    if (v[0].equals("e") && end == n && n >= 2) sign = "ේ";    // word-final e is usually long (මගේ, ආදරේ, මේ)
                    if (v[0].equals("a") && j == longA) sign = "ා";
                    if (v[0].equals("o") && end == n && n >= 3) sign = "ෝ";     // word-final o is usually long (අම්මෝ, කව්දෝ)
                    if (v[0].equals("ai") && end == n) sign = "යි";             // ලස්සනයි, කියයි
                    if (v[0].equals("au")) sign = "වු";                         // කවුද, මවුනි (ෞ is rare)
                    out.append(letter).append(sign);
                    i = end;
                } else if (c[0].equals("y") && j < n && lw.charAt(j) == 'y' && i > 0) {
                    out.append(letter).append("ි");                       // අයියෝ, දෙයියෝ
                    i = j;
                } else {
                    out.append(letter).append(HAL);
                    i = j;
                }
            } else {
                String[] v = match(VOW, lw, i);
                if (v != null) {
                    String ind = v[1];
                    if (v[0].equals("e") && i + 1 == n && n > 1) ind = "ඒ";
                    boolean afterVowel = i > 0 && "aeiou".indexOf(lw.charAt(i - 1)) >= 0;
                    if (afterVowel) {   // two vowels in a row: ආදරෙයි, කවුද
                        if (v[0].equals("i")) ind = "යි";
                        else if (v[0].equals("ii") || v[0].equals("ee")) ind = "යී";
                        else if (v[0].equals("u")) ind = "වු";
                        else if (v[0].equals("uu") || v[0].equals("oo")) ind = "වූ";
                    }
                    out.append(ind);
                    i += v[0].length();
                    while (i < n && v[0].length() == 2 && v[0].charAt(0) == v[0].charAt(1) && lw.charAt(i) == v[0].charAt(1)) i++;
                } else {
                    out.append(w.charAt(i));
                    i++;
                }
            }
            if (m != null) for (int k = from; k < i; k++) m[k] = unitStart;
        }
        if (m != null) m[n] = out.length();
        return out.toString();
    }

    /** Nearest position at or before i that starts a letter (not a vowel sign, virama or joiner). */
    private static int syllableStart(String s, int i) {
        i = Math.max(0, Math.min(i, s.length()));
        while (i > 0 && i < s.length()) {
            char c = s.charAt(i);
            if ((c >= '\u0DCA' && c <= '\u0DDF') || c == '\u0DF2' || c == '\u0DF3' || c == '\u200D' || c == '\u0D82' || c == '\u0D83') i--;
            else if (i > 0 && s.charAt(i - 1) == '\u200D') i--;
            else break;
        }
        return i;
    }

    /** Every converted word, in order: {Singlish, Sinhala}. Used to learn from the person's fixes. */
    public static java.util.List<String[]> wordPairs(String text) {
        java.util.List<String[]> out = new java.util.ArrayList<String[]>();
        Matcher t = TOKEN.matcher(text);
        while (t.find()) {
            Matcher w = WORD.matcher(t.group());
            while (w.find()) {
                String g = word(w.group());
                if (!g.equals(w.group())) out.add(new String[]{w.group().toLowerCase(java.util.Locale.ROOT), g});
            }
        }
        return out;
    }

    /**
     * Compares the converted text with what the person saved, and returns the words they corrected:
     * {Singlish, their Sinhala}. Lines and words are matched in order; lines whose word count changed are skipped.
     */
    public static java.util.List<String[]> corrections(String original, String converted, String saved) {
        java.util.Map<String, String> source = new java.util.HashMap<String, String>();
        for (String[] p : wordPairs(original)) if (!source.containsKey(p[1])) source.put(p[1], p[0]);
        java.util.List<String[]> out = new java.util.ArrayList<String[]>();
        String[] a = converted.split("\n", -1), b = saved.split("\n", -1);
        if (a.length != b.length) return out;
        Pattern si = Pattern.compile("[\u0D80-\u0DFF\u200D]+");
        for (int i = 0; i < a.length; i++) {
            if (a[i].equals(b[i])) continue;
            java.util.List<String> wa = new java.util.ArrayList<String>(), wb = new java.util.ArrayList<String>();
            Matcher m = si.matcher(a[i]);
            while (m.find()) wa.add(m.group());
            m = si.matcher(b[i]);
            while (m.find()) wb.add(m.group());
            if (wa.size() != wb.size()) continue;
            for (int k = 0; k < wa.size(); k++) {
                if (wa.get(k).equals(wb.get(k))) continue;
                String src = source.get(wa.get(k));
                if (src != null) out.add(new String[]{src, wb.get(k)});
            }
        }
        return out;
    }

    private static String[] match(String[][] table, String s, int at) {
        for (String[] e : table) if (s.startsWith(e[0], at)) return e;
        return null;
    }

    // ── whole song sheets ──

    /**
     * Converts the words of a song sheet to Sinhala letters. Chord lines, tabs and section labels stay as they are;
     * chords above lyrics are re-spaced so each stays over the same syllable (measured with the editor's font).
     */
    public static String convertSheet(String body, SongParser.Measurer ms) {
        if (looksHindi(body)) return body;
        StringBuilder out = new StringBuilder();
        float spaceW = Math.max(1e-4f, ms.width(" "));
        for (SongParser.Block b : SongParser.parse(body, ms)) {
            switch (b.kind) {
                case BLANK: out.append('\n'); break;
                case HEADER: out.append('[').append(b.text).append("]\n"); break;
                case TAB: for (String l : b.lines) out.append(l).append('\n'); break;
                case LINE: {
                    if (b.chordLine != null && b.lyricLine == null) { out.append(b.chordLine).append('\n'); break; }
                    // whole lyric line + where each chord sits in it
                    StringBuilder lyric = new StringBuilder();
                    java.util.List<String> chords = new java.util.ArrayList<String>();
                    java.util.List<Integer> at = new java.util.ArrayList<Integer>();
                    for (SongParser.Segment g : b.segments) {
                        if (g.chord != null) { chords.add(g.chord); at.add(lyric.length()); }
                        lyric.append(g.text);
                    }
                    if (chords.isEmpty() && INFO.matcher(lyric).find()) { out.append(lyric).append('\n'); break; }
                    int[] map = new int[lyric.length() + 1];
                    String conv = convert(lyric.toString(), map);
                    if (b.chordLine != null) {
                        StringBuilder cl = new StringBuilder();
                        for (int k = 0; k < chords.size(); k++) {
                            int off = map[Math.min(at.get(k), lyric.length())];
                            int col = Math.round(ms.width(conv.substring(0, off)) / spaceW);
                            col = Math.max(col, cl.length() == 0 ? 0 : cl.length() + 1);
                            while (cl.length() < col) cl.append(' ');
                            cl.append(chords.get(k));
                        }
                        out.append(cl).append('\n').append(conv.replaceAll("\\s+$", "")).append('\n');
                    } else if (!chords.isEmpty()) {
                        StringBuilder line = new StringBuilder(conv);
                        for (int k = chords.size() - 1; k >= 0; k--)
                            line.insert(map[Math.min(at.get(k), lyric.length())], "[" + chords.get(k) + "]");
                        out.append(line).append('\n');
                    } else {
                        out.append(conv).append('\n');
                    }
                    break;
                }
            }
        }
        return out.toString();
    }
}
