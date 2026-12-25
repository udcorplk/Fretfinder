package com.fretfinder.app;

import java.util.HashMap;
import java.util.Map;

/**
 * Lets people search Sinhala song titles by typing them in English letters ("Singlish"):
 * "sanda kinnari" finds සඳ කින්නරී. Both sides are turned into a loose sound-alike key.
 * Pure Java (testable off-device).
 */
public final class Singlish {
    private Singlish() {}

    private static final Map<Character, String> CONS = new HashMap<Character, String>();
    private static final Map<Character, String> VOW = new HashMap<Character, String>();
    private static final Map<Character, String> SIGN = new HashMap<Character, String>();

    private static void c(String s, String r) { CONS.put(s.charAt(0), r); }
    private static void v(String s, String r) { VOW.put(s.charAt(0), r); }
    private static void g(String s, String r) { SIGN.put(s.charAt(0), r); }

    static {
        v("අ", "a"); v("ආ", "aa"); v("ඇ", "ae"); v("ඈ", "aae"); v("ඉ", "i"); v("ඊ", "ii"); v("උ", "u"); v("ඌ", "uu");
        v("ඍ", "ru"); v("ඎ", "ruu"); v("එ", "e"); v("ඒ", "ee"); v("ඓ", "ai"); v("ඔ", "o"); v("ඕ", "oo"); v("ඖ", "au");
        c("ක", "k"); c("ඛ", "kh"); c("ග", "g"); c("ඝ", "gh"); c("ඞ", "ng"); c("ඟ", "ng");
        c("ච", "ch"); c("ඡ", "chh"); c("ජ", "j"); c("ඣ", "jh"); c("ඤ", "ny"); c("ඥ", "gn"); c("ඦ", "nj");
        c("ට", "t"); c("ඨ", "th"); c("ඩ", "d"); c("ඪ", "dh"); c("ණ", "n"); c("ඬ", "nd");
        c("ත", "th"); c("ථ", "th"); c("ද", "d"); c("ධ", "dh"); c("න", "n"); c("ඳ", "nd");
        c("ප", "p"); c("ඵ", "ph"); c("බ", "b"); c("භ", "bh"); c("ම", "m"); c("ඹ", "mb");
        c("ය", "y"); c("ර", "r"); c("ල", "l"); c("ව", "w"); c("ශ", "sh"); c("ෂ", "sh"); c("ස", "s"); c("හ", "h");
        c("ළ", "l"); c("ෆ", "f");
        g("ා", "aa"); g("ැ", "ae"); g("ෑ", "aae"); g("ි", "i"); g("ී", "ii"); g("ු", "u"); g("ූ", "uu");
        g("ෘ", "ru"); g("ෲ", "ruu"); g("ෙ", "e"); g("ේ", "ee"); g("ෛ", "ai"); g("ො", "o"); g("ෝ", "oo"); g("ෞ", "au");
        g("ෟ", "lu"); g("්", "");
    }

    /** Sinhala script → Latin letters (other characters are kept as they are). */
    public static String romanize(String s) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (CONS.containsKey(ch)) {
                out.append(CONS.get(ch));
                // look past joiners for a vowel sign or virama; otherwise the inherent "a"
                int j = i + 1;
                while (j < s.length() && (s.charAt(j) == '‍' || s.charAt(j) == '‌')) j++;
                if (j < s.length() && SIGN.containsKey(s.charAt(j))) {
                    out.append(SIGN.get(s.charAt(j)));
                    i = j;
                } else {
                    out.append('a');
                }
            } else if (VOW.containsKey(ch)) {
                out.append(VOW.get(ch));
            } else if (ch == 'ං') {
                out.append("n");
            } else if (ch == 'ඃ') {
                out.append("h");
            } else if (SIGN.containsKey(ch) || ch == '‍' || ch == '‌') {
                // stray sign: skip
            } else {
                out.append(ch);
            }
        }
        return out.toString();
    }

    /** Loose sound-alike key: lower case, letters only, common spelling variations folded together. */
    public static String key(String s) {
        String t = romanize(s).toLowerCase();
        t = t.replaceAll("[^a-z0-9]", "");
        t = t.replace("chh", "ch").replace("th", "t").replace("dh", "d").replace("kh", "k").replace("gh", "g")
                .replace("bh", "b").replace("ph", "p").replace("jh", "j").replace("sh", "s").replace("w", "v")
                .replace("aae", "a").replace("ae", "a").replace("aa", "a").replace("ii", "i")
                .replace("oo", "o").replace("uu", "u").replace("ru", "ri").replace("y", "i").replace("z", "s")
                .replace("e", "i");   // Singlish "ee" can mean a long i (geetha) or a long e (aadare)
        // collapse doubled letters (kinnari / kinari, puththu / putu)
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < t.length(); i++) if (i == 0 || t.charAt(i) != t.charAt(i - 1)) b.append(t.charAt(i));
        return b.toString();
    }

    /** True if the query matches the text directly, or by sound in either script. */
    public static boolean matches(String text, String query) {
        String q = query.trim().toLowerCase();
        if (q.isEmpty()) return true;
        if (text.toLowerCase().contains(q)) return true;
        String kq = key(q);
        return kq.length() >= 2 && key(text).contains(kq);
    }
}
